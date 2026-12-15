package com.example.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh
import kotlin.math.truncate

internal class CRuntimeException(
    val line: Int,
    override val message: String,
    val signal: String? = null
) : RuntimeException(message)

// Zero-overhead control-flow signals
private object BreakSignal : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

private object ContinueSignal : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

private class ReturnSignal(val value: CValue) : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

private class ExitSignal(val exitCode: Int) : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

internal data class CValue(
    val type: CType,
    val intVal: Long = 0L,
    val floatVal: Double = 0.0,
    val ptrAddr: Int = 0
) {
    fun isTruthy(): Boolean = when {
        type is CType.Pointer -> ptrAddr != 0
        type.isFloating -> floatVal != 0.0
        else -> intVal != 0L
    }

    fun toLong(): Long = when {
        type is CType.Pointer -> ptrAddr.toLong()
        type.isFloating -> floatVal.toLong()
        else -> intVal
    }

    fun toDouble(): Double = when {
        type is CType.Pointer -> ptrAddr.toDouble()
        type.isFloating -> floatVal
        type.isUnsigned && type == CType.ULong64 -> intVal.toULong().toDouble()
        else -> intVal.toDouble()
    }

    fun toInt(): Int = toLong().toInt()

    fun castTo(target: CType): CValue = when (target) {
        CType.Void -> CValue(CType.Void)
        CType.Bool -> CValue(CType.Bool, intVal = if (isTruthy()) 1L else 0L)
        CType.Char -> CValue(CType.Char, intVal = toLong().toByte().toLong())
        CType.UChar -> CValue(CType.UChar, intVal = toLong() and 0xFFL)
        CType.Short -> CValue(CType.Short, intVal = toLong().toShort().toLong())
        CType.UShort -> CValue(CType.UShort, intVal = toLong() and 0xFFFFL)
        CType.Int32 -> CValue(CType.Int32, intVal = toLong().toInt().toLong())
        CType.UInt32 -> CValue(CType.UInt32, intVal = toLong() and 0xFFFFFFFFL)
        CType.Long64 -> CValue(CType.Long64, intVal = toLong())
        CType.ULong64 -> CValue(CType.ULong64, intVal = toLong())
        CType.Float32 -> CValue(CType.Float32, floatVal = toDouble().toFloat().toDouble())
        CType.Float64 -> CValue(CType.Float64, floatVal = toDouble())
        is CType.Pointer -> CValue(target, ptrAddr = if (type is CType.Pointer) ptrAddr else toInt())
        is CType.Array -> CValue(CType.Pointer(target.element), ptrAddr = ptrAddr)
        is CType.Struct -> CValue(target, ptrAddr = ptrAddr)
    }

    companion object {
        val VOID = CValue(CType.Void)
        fun intVal(v: Int) = CValue(CType.Int32, intVal = v.toLong())
        fun longVal(v: Long) = CValue(CType.Long64, intVal = v)
        fun doubleVal(v: Double) = CValue(CType.Float64, floatVal = v)
        fun ptr(addr: Int, base: CType = CType.Void) = CValue(CType.Pointer(base), ptrAddr = addr)
    }
}

private data class CPlace(val addr: Int, val type: CType)

private data class CStructLayout(
    val name: String,
    val isUnion: Boolean,
    val totalSize: Int,
    val fields: Map<String, CFieldLayout>,
    val orderedFields: List<CFieldLayout>
)

private data class CFieldLayout(
    val name: String,
    val type: CType,
    val offset: Int
)

// =============================================================================
// Simulated Little-Endian Flat Memory (Stack + Heap + Interned Strings)
// =============================================================================

internal class CMemory {
    private var bytes = ByteArray(262_144) // 256 KB initial
    private var nextOffset = 16 // Leave offset 0..15 unused
    private val allocSizes = HashMap<Int, Int>()
    private val internedStrings = HashMap<String, Int>()

    fun alloc(sizeBytes: Int, zeroInit: Boolean = true, line: Int = 1): Int {
        val actual = max(1, sizeBytes)
        val alignedOffset = (nextOffset + 7) and 7.inv()
        val endOffset = alignedOffset + actual
        if (endOffset > MAX_MEMORY_BYTES) {
            throw CRuntimeException(line, "Out of memory: exceeded ${MAX_MEMORY_BYTES / (1024 * 1024)} MB sandbox limit")
        }
        ensureCapacity(endOffset)
        if (zeroInit) {
            for (i in alignedOffset until endOffset) bytes[i] = 0
        }
        nextOffset = endOffset
        val addr = BASE_ADDR + alignedOffset
        allocSizes[addr] = actual
        return addr
    }

    fun realloc(addr: Int, newSize: Int, line: Int): Int {
        if (addr == 0) return alloc(newSize, zeroInit = false, line = line)
        val oldSize = allocSizes[addr] ?: 0
        val newAddr = alloc(newSize, zeroInit = false, line = line)
        val copyCount = min(oldSize, max(0, newSize))
        if (copyCount > 0) {
            copyBytes(newAddr, addr, copyCount, line)
        }
        allocSizes.remove(addr)
        return newAddr
    }

    fun free(addr: Int) {
        if (addr != 0) allocSizes.remove(addr)
    }

    fun internString(text: String): Int {
        return internedStrings.getOrPut(text) {
            val encoded = text.toByteArray(Charsets.UTF_8)
            val addr = alloc(encoded.size + 1, zeroInit = true)
            val off = toOffset(addr, 1)
            encoded.copyInto(bytes, off)
            bytes[off + encoded.size] = 0
            addr
        }
    }

    private fun ensureCapacity(required: Int) {
        if (required <= bytes.size) return
        var newCap = bytes.size
        while (newCap < required) newCap = min(MAX_MEMORY_BYTES, newCap * 2)
        bytes = bytes.copyOf(newCap)
    }

    private fun toOffset(addr: Int, line: Int): Int {
        if (addr == 0) {
            throw CRuntimeException(line, "Null pointer dereference (address 0x0)", signal = "SIGSEGV")
        }
        val off = addr - BASE_ADDR
        if (off < 0 || off >= bytes.size) {
            throw CRuntimeException(line, "Invalid memory access at address 0x${addr.toString(16)}", signal = "SIGSEGV")
        }
        return off
    }

    fun readByte(addr: Int, line: Int): Byte = bytes[toOffset(addr, line)]

    fun writeByte(addr: Int, value: Byte, line: Int) {
        bytes[toOffset(addr, line)] = value
    }

    fun readShort(addr: Int, line: Int): Short {
        val o = toOffset(addr, line)
        if (o + 2 > bytes.size) throw CRuntimeException(line, "Out-of-bounds memory read", signal = "SIGSEGV")
        val lo = bytes[o].toInt() and 0xFF
        val hi = bytes[o + 1].toInt() and 0xFF
        return ((hi shl 8) or lo).toShort()
    }

    fun writeShort(addr: Int, value: Short, line: Int) {
        val o = toOffset(addr, line)
        if (o + 2 > bytes.size) throw CRuntimeException(line, "Out-of-bounds memory write", signal = "SIGSEGV")
        val v = value.toInt()
        bytes[o] = (v and 0xFF).toByte()
        bytes[o + 1] = ((v ushr 8) and 0xFF).toByte()
    }

    fun readInt(addr: Int, line: Int): Int {
        val o = toOffset(addr, line)
        if (o + 4 > bytes.size) throw CRuntimeException(line, "Out-of-bounds memory read", signal = "SIGSEGV")
        return (bytes[o].toInt() and 0xFF) or
            ((bytes[o + 1].toInt() and 0xFF) shl 8) or
            ((bytes[o + 2].toInt() and 0xFF) shl 16) or
            ((bytes[o + 3].toInt() and 0xFF) shl 24)
    }

    fun writeInt(addr: Int, value: Int, line: Int) {
        val o = toOffset(addr, line)
        if (o + 4 > bytes.size) throw CRuntimeException(line, "Out-of-bounds memory write", signal = "SIGSEGV")
        bytes[o] = (value and 0xFF).toByte()
        bytes[o + 1] = ((value ushr 8) and 0xFF).toByte()
        bytes[o + 2] = ((value ushr 16) and 0xFF).toByte()
        bytes[o + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    fun readLong(addr: Int, line: Int): Long {
        val lo = readInt(addr, line).toLong() and 0xFFFFFFFFL
        val hi = readInt(addr + 4, line).toLong() and 0xFFFFFFFFL
        return (hi shl 32) or lo
    }

    fun writeLong(addr: Int, value: Long, line: Int) {
        writeInt(addr, (value and 0xFFFFFFFFL).toInt(), line)
        writeInt(addr + 4, ((value ushr 32) and 0xFFFFFFFFL).toInt(), line)
    }

    fun readFloat(addr: Int, line: Int): Float = Float.fromBits(readInt(addr, line))
    fun writeFloat(addr: Int, value: Float, line: Int) = writeInt(addr, value.toBits(), line)

    fun readDouble(addr: Int, line: Int): Double = Double.fromBits(readLong(addr, line))
    fun writeDouble(addr: Int, value: Double, line: Int) = writeLong(addr, value.toBits(), line)

    fun copyBytes(dstAddr: Int, srcAddr: Int, count: Int, line: Int) {
        if (count <= 0) return
        val dstOff = toOffset(dstAddr, line)
        val srcOff = toOffset(srcAddr, line)
        if (dstOff + count > bytes.size || srcOff + count > bytes.size) {
            throw CRuntimeException(line, "Out-of-bounds memory copy", signal = "SIGSEGV")
        }
        bytes.copyInto(bytes, destinationOffset = dstOff, startIndex = srcOff, endIndex = srcOff + count)
    }

    fun fillBytes(dstAddr: Int, value: Byte, count: Int, line: Int) {
        if (count <= 0) return
        val dstOff = toOffset(dstAddr, line)
        if (dstOff + count > bytes.size) {
            throw CRuntimeException(line, "Out-of-bounds memset", signal = "SIGSEGV")
        }
        bytes.fill(value, dstOff, dstOff + count)
    }

    fun readCString(addr: Int, line: Int, maxLen: Int = 65536): String {
        if (addr == 0) return "(null)"
        val startOff = toOffset(addr, line)
        var endOff = startOff
        val limit = min(bytes.size, startOff + maxLen)
        while (endOff < limit && bytes[endOff] != 0.toByte()) endOff++
        return bytes.decodeToString(startOff, endOff)
    }

    fun writeCString(addr: Int, text: String, line: Int, maxBytes: Int = Int.MAX_VALUE) {
        val encoded = text.toByteArray(Charsets.UTF_8)
        val count = min(encoded.size, max(0, maxBytes - 1))
        val off = toOffset(addr, line)
        if (off + count + 1 > bytes.size) {
            throw CRuntimeException(line, "String buffer overflow", signal = "SIGSEGV")
        }
        encoded.copyInto(bytes, off, 0, count)
        bytes[off + count] = 0
    }

    companion object {
        private const val BASE_ADDR = 0x10000
        private const val MAX_MEMORY_BYTES = 8 * 1024 * 1024
    }
}

// =============================================================================
// Stdin Reader + Scanf/Printf Engine
// =============================================================================

internal class CStdinReader(private val data: String) {
    var pos: Int = 0
    var exhaustedOnRead: Boolean = false

    fun isEof(): Boolean = pos >= data.length

    fun readChar(): Int {
        if (pos >= data.length) {
            exhaustedOnRead = true
            return -1
        }
        return data[pos++].code
    }

    fun skipWhitespace() {
        while (pos < data.length && data[pos].isWhitespace()) pos++
    }

    fun readLine(maxChars: Int, keepNewline: Boolean): String? {
        if (pos >= data.length) {
            exhaustedOnRead = true
            return null
        }
        val sb = StringBuilder()
        var count = 0
        while (pos < data.length && count < maxChars) {
            val c = data[pos++]
            if (c == '\r') {
                if (pos < data.length && data[pos] == '\n') pos++
                if (keepNewline && count < maxChars) sb.append('\n')
                break
            }
            if (c == '\n') {
                if (keepNewline) sb.append('\n')
                break
            }
            sb.append(c)
            count++
        }
        return sb.toString()
    }

    fun readWord(maxWidth: Int = Int.MAX_VALUE): String? {
        skipWhitespace()
        if (pos >= data.length) {
            exhaustedOnRead = true
            return null
        }
        val sb = StringBuilder()
        while (pos < data.length && !data[pos].isWhitespace() && sb.length < maxWidth) {
            sb.append(data[pos++])
        }
        return sb.toString()
    }

    fun readIntegerToken(base: Int, maxWidth: Int = Int.MAX_VALUE): String? {
        skipWhitespace()
        if (pos >= data.length) {
            exhaustedOnRead = true
            return null
        }
        val start = pos
        val sb = StringBuilder()
        if (pos < data.length && (data[pos] == '+' || data[pos] == '-') && sb.length < maxWidth) {
            sb.append(data[pos++])
        }
        if (base == 16 && pos + 1 < data.length && data[pos] == '0' &&
            (data[pos + 1] == 'x' || data[pos + 1] == 'X') && sb.length + 2 <= maxWidth
        ) {
            pos += 2
        }
        val digitsStart = sb.length
        while (pos < data.length && sb.length < maxWidth) {
            val c = data[pos]
            val valid = when (base) {
                8 -> c in '0'..'7'
                16 -> c.isDigit() || c in 'a'..'f' || c in 'A'..'F'
                else -> c.isDigit()
            }
            if (!valid) break
            sb.append(c)
            pos++
        }
        if (sb.length == digitsStart) {
            pos = start
            return null
        }
        return sb.toString()
    }

    fun readFloatToken(maxWidth: Int = Int.MAX_VALUE): String? {
        skipWhitespace()
        if (pos >= data.length) {
            exhaustedOnRead = true
            return null
        }
        val start = pos
        val sb = StringBuilder()
        if (pos < data.length && (data[pos] == '+' || data[pos] == '-') && sb.length < maxWidth) {
            sb.append(data[pos++])
        }
        var hasDigits = false
        while (pos < data.length && data[pos].isDigit() && sb.length < maxWidth) {
            sb.append(data[pos++]); hasDigits = true
        }
        if (pos < data.length && data[pos] == '.' && sb.length < maxWidth) {
            sb.append(data[pos++])
            while (pos < data.length && data[pos].isDigit() && sb.length < maxWidth) {
                sb.append(data[pos++]); hasDigits = true
            }
        }
        if (hasDigits && pos < data.length && (data[pos] == 'e' || data[pos] == 'E') && sb.length < maxWidth) {
            val expPos = pos
            val expLen = sb.length
            sb.append(data[pos++])
            if (pos < data.length && (data[pos] == '+' || data[pos] == '-') && sb.length < maxWidth) {
                sb.append(data[pos++])
            }
            var expDigits = false
            while (pos < data.length && data[pos].isDigit() && sb.length < maxWidth) {
                sb.append(data[pos++]); expDigits = true
            }
            if (!expDigits) {
                pos = expPos
                sb.setLength(expLen)
            }
        }
        if (!hasDigits) {
            pos = start
            return null
        }
        return sb.toString()
    }

    fun readScanset(spec: String, negated: Boolean, maxWidth: Int = Int.MAX_VALUE): String? {
        if (pos >= data.length) {
            exhaustedOnRead = true
            return null
        }
        val sb = StringBuilder()
        while (pos < data.length && sb.length < maxWidth) {
            val c = data[pos]
            val matches = if (negated) c !in spec else c in spec
            if (!matches) break
            sb.append(c)
            pos++
        }
        return if (sb.isEmpty()) null else sb.toString()
    }
}

// =============================================================================
// C99/C11 AST Interpreter
// =============================================================================

internal class CInterpreterEngine(
    private val program: CProgram,
    rawStdin: String,
    private val maxSteps: Long,
    private val timeoutMs: Long
) {
    private val mem = CMemory()
    private val stdin = CStdinReader(rawStdin)
    val stdout = StringBuilder()
    val stderr = StringBuilder()
    val stdinWasExhausted: Boolean get() = stdin.exhaustedOnRead

    private val structLayouts = HashMap<String, CStructLayout>()
    private val functionsByName = HashMap<String, CFuncDef>()
    private val globalScope = HashMap<String, CPlace>()
    private val scopes = ArrayDeque<HashMap<String, CPlace>>()
    private val staticLocals = HashMap<String, CPlace>()
    private var randState: Long = 1L
    private var steps: Long = 0L
    private val startNs: Long = System.nanoTime()
    private val deadlineNs: Long = startNs + timeoutMs * 1_000_000L
    private var callDepth: Int = 0

    fun run(): Int {
        // 1. Register functions
        program.functions.forEach { fn -> functionsByName[fn.name] = fn }

        // 2. Compute struct/union layouts
        program.structs.values.forEach { computeStructLayout(it) }

        // 3. Allocate & initialize globals
        for (decl in program.globalDecls) {
            declareVarInScope(decl, globalScope, staticKey = null)
        }

        // 4. Find and invoke main()
        val mainFn = functionsByName["main"]
            ?: throw CCompileException(1, 1, "undefined reference to 'main'")

        return try {
            val args = if (mainFn.params.size >= 2) {
                listOf(CValue.intVal(1), CValue.ptr(0, CType.Pointer(CType.Char)))
            } else if (mainFn.params.size == 1) {
                listOf(CValue.intVal(1))
            } else {
                emptyList()
            }
            val ret = callUserFunction(mainFn, args, mainFn.line)
            if (mainFn.returnType == CType.Void) 0 else ret.toInt()
        } catch (ex: ExitSignal) {
            ex.exitCode
        }
    }

    private fun checkLimits(line: Int) {
        steps++
        if (steps > maxSteps) {
            throw CRuntimeException(
                line,
                "Execution stopped after $maxSteps steps (possible infinite loop).",
                signal = "SIGKILL"
            )
        }
        if ((steps and 255L) == 0L && System.nanoTime() > deadlineNs) {
            throw CRuntimeException(
                line,
                "Execution timed out after ${timeoutMs}ms (possible infinite loop).",
                signal = "SIGKILL"
            )
        }
    }

    // -------------------------------------------------------------------------
    // Type sizing & memory read/write
    // -------------------------------------------------------------------------

    private fun computeStructLayout(def: CStructDef): CStructLayout {
        structLayouts[def.name]?.let { return it }
        val fieldsMap = LinkedHashMap<String, CFieldLayout>()
        val ordered = mutableListOf<CFieldLayout>()
        var offset = 0
        var maxUnionSize = 0
        for (f in def.fields) {
            val fieldType = resolveArrayType(f.baseType, f.arrayDimExprs, f.line)
            val fSize = sizeOfType(fieldType, f.line)
            val fOffset = if (def.isUnion) 0 else offset
            val layout = CFieldLayout(f.name, fieldType, fOffset)
            fieldsMap[f.name] = layout
            ordered.add(layout)
            if (def.isUnion) {
                maxUnionSize = max(maxUnionSize, fSize)
            } else {
                offset += fSize
            }
        }
        val total = max(1, if (def.isUnion) maxUnionSize else offset)
        val result = CStructLayout(def.name, def.isUnion, total, fieldsMap, ordered)
        structLayouts[def.name] = result
        return result
    }

    private fun sizeOfType(type: CType, line: Int): Int = when (type) {
        CType.Void -> 1
        CType.Bool, CType.Char, CType.UChar -> 1
        CType.Short, CType.UShort -> 2
        CType.Int32, CType.UInt32, CType.Float32 -> 4
        CType.Long64, CType.ULong64, CType.Float64 -> 8
        is CType.Pointer -> 8
        is CType.Array -> max(1, type.length) * sizeOfType(type.element, line)
        is CType.Struct -> {
            val layout = structLayouts[type.name]
                ?: program.structs[type.name]?.let { computeStructLayout(it) }
                ?: throw CRuntimeException(line, "Incomplete struct type '${type.name}'")
            layout.totalSize
        }
    }

    private fun readFromMemory(addr: Int, type: CType, line: Int): CValue = when (type) {
        CType.Void -> CValue.VOID
        CType.Bool -> CValue(CType.Bool, intVal = if (mem.readByte(addr, line).toInt() != 0) 1L else 0L)
        CType.Char -> CValue(CType.Char, intVal = mem.readByte(addr, line).toLong())
        CType.UChar -> CValue(CType.UChar, intVal = mem.readByte(addr, line).toLong() and 0xFFL)
        CType.Short -> CValue(CType.Short, intVal = mem.readShort(addr, line).toLong())
        CType.UShort -> CValue(CType.UShort, intVal = mem.readShort(addr, line).toLong() and 0xFFFFL)
        CType.Int32 -> CValue(CType.Int32, intVal = mem.readInt(addr, line).toLong())
        CType.UInt32 -> CValue(CType.UInt32, intVal = mem.readInt(addr, line).toLong() and 0xFFFFFFFFL)
        CType.Long64 -> CValue(CType.Long64, intVal = mem.readLong(addr, line))
        CType.ULong64 -> CValue(CType.ULong64, intVal = mem.readLong(addr, line))
        CType.Float32 -> CValue(CType.Float32, floatVal = mem.readFloat(addr, line).toDouble())
        CType.Float64 -> CValue(CType.Float64, floatVal = mem.readDouble(addr, line))
        is CType.Pointer -> CValue(type, ptrAddr = mem.readLong(addr, line).toInt())
        is CType.Array -> CValue(CType.Pointer(type.element), ptrAddr = addr)
        is CType.Struct -> CValue(type, ptrAddr = addr)
    }

    private fun writeToMemory(addr: Int, type: CType, value: CValue, line: Int) {
        val casted = value.castTo(type)
        when (type) {
            CType.Void -> Unit
            CType.Bool -> mem.writeByte(addr, if (casted.intVal != 0L) 1 else 0, line)
            CType.Char, CType.UChar -> mem.writeByte(addr, casted.intVal.toByte(), line)
            CType.Short, CType.UShort -> mem.writeShort(addr, casted.intVal.toShort(), line)
            CType.Int32, CType.UInt32 -> mem.writeInt(addr, casted.intVal.toInt(), line)
            CType.Long64, CType.ULong64 -> mem.writeLong(addr, casted.intVal, line)
            CType.Float32 -> mem.writeFloat(addr, casted.floatVal.toFloat(), line)
            CType.Float64 -> mem.writeDouble(addr, casted.floatVal, line)
            is CType.Pointer -> mem.writeLong(addr, casted.ptrAddr.toLong(), line)
            is CType.Struct -> {
                if (value.ptrAddr != 0 && value.ptrAddr != addr) {
                    mem.copyBytes(addr, value.ptrAddr, sizeOfType(type, line), line)
                }
            }
            is CType.Array -> {
                if (value.ptrAddr != 0 && value.ptrAddr != addr) {
                    mem.copyBytes(addr, value.ptrAddr, sizeOfType(type, line), line)
                }
            }
        }
    }

    private fun resolveArrayType(base: CType, dimExprs: List<CExpr?>, line: Int, init: CInit? = null): CType {
        if (dimExprs.isEmpty()) return base
        var t = base
        for (idx in dimExprs.lastIndex downTo 0) {
            val dimExpr = dimExprs[idx]
            val len = if (dimExpr != null) {
                val evaluated = evalExpr(dimExpr).toInt()
                if (evaluated < 0) throw CRuntimeException(line, "Negative array size ($evaluated)")
                evaluated
            } else {
                // Infer unsized first dimension from initializer (e.g., `int a[] = {1, 2, 3}` or `char s[] = "hi"`)
                when {
                    idx == 0 && init is CInit.ListInit -> max(1, init.items.size)
                    idx == 0 && init is CInit.ExprInit && init.expr is CExpr.StringLit ->
                        init.expr.value.toByteArray(Charsets.UTF_8).size + 1
                    else -> 1
                }
            }
            t = CType.Array(t, len)
        }
        return t
    }

    // -------------------------------------------------------------------------
    // Variable Declaration & Scope Management
    // -------------------------------------------------------------------------

    private fun lookupVar(name: String): CPlace? {
        for (i in scopes.lastIndex downTo 0) {
            scopes[i][name]?.let { return it }
        }
        return globalScope[name]
    }

    private fun declareVarInScope(decl: CVarDecl, targetScope: HashMap<String, CPlace>, staticKey: String?) {
        if (staticKey != null) {
            staticLocals[staticKey]?.let { existing ->
                targetScope[decl.name] = existing
                return
            }
        }

        val fullType = resolveArrayType(decl.baseType, decl.arrayDimExprs, decl.line, decl.initializer)
        val byteSize = sizeOfType(fullType, decl.line)
        val addr = mem.alloc(byteSize, zeroInit = true, line = decl.line)
        val place = CPlace(addr, fullType)
        targetScope[decl.name] = place
        if (staticKey != null) {
            staticLocals[staticKey] = place
        }

        val init = decl.initializer ?: return
        applyInitializer(addr, fullType, init, decl.line)
    }

    private fun applyInitializer(addr: Int, type: CType, init: CInit, line: Int) {
        when (type) {
            is CType.Array -> {
                if (type.element == CType.Char || type.element == CType.UChar) {
                    if (init is CInit.ExprInit && init.expr is CExpr.StringLit) {
                        mem.writeCString(addr, init.expr.value, line, maxBytes = type.length)
                        return
                    }
                }
                val elemSize = sizeOfType(type.element, line)
                if (init is CInit.ListInit) {
                    var cursor = 0
                    for (item in init.items) {
                        if (cursor >= type.length) break
                        if (item is CInit.ListInit && type.element is CType.Array) {
                            applyInitializer(addr + cursor * elemSize, type.element, item, line)
                            cursor++
                        } else if (type.element is CType.Array && item is CInit.ExprInit) {
                            // Flat initializer for 2D array: `int a[2][2] = {1, 2, 3, 4}`
                            val flatElems = flattenInitExprs(init)
                            val innerLeaf = leafElementType(type)
                            val leafSize = sizeOfType(innerLeaf, line)
                            val totalLeafCount = sizeOfType(type, line) / max(1, leafSize)
                            for (i in 0 until min(flatElems.size, totalLeafCount)) {
                                writeToMemory(addr + i * leafSize, innerLeaf, evalExpr(flatElems[i]), line)
                            }
                            return
                        } else {
                            applyInitializer(addr + cursor * elemSize, type.element, item, line)
                            cursor++
                        }
                    }
                }
            }
            is CType.Struct -> {
                val layout = structLayouts[type.name]
                    ?: program.structs[type.name]?.let { computeStructLayout(it) }
                    ?: return
                when (init) {
                    is CInit.ExprInit -> {
                        val v = evalExpr(init.expr)
                        writeToMemory(addr, type, v, line)
                    }
                    is CInit.ListInit -> {
                        val count = min(init.items.size, layout.orderedFields.size)
                        for (i in 0 until count) {
                            val field = layout.orderedFields[i]
                            applyInitializer(addr + field.offset, field.type, init.items[i], line)
                        }
                    }
                }
            }
            else -> {
                when (init) {
                    is CInit.ExprInit -> writeToMemory(addr, type, evalExpr(init.expr), line)
                    is CInit.ListInit -> {
                        val first = init.items.firstOrNull()
                        if (first != null) applyInitializer(addr, type, first, line)
                    }
                }
            }
        }
    }

    private fun flattenInitExprs(init: CInit): List<CExpr> = when (init) {
        is CInit.ExprInit -> listOf(init.expr)
        is CInit.ListInit -> init.items.flatMap { flattenInitExprs(it) }
    }

    private fun leafElementType(type: CType): CType = when (type) {
        is CType.Array -> leafElementType(type.element)
        else -> type
    }

    // -------------------------------------------------------------------------
    // Statements Execution
    // -------------------------------------------------------------------------

    private fun execBlock(block: CStmt.Block, pushNewScope: Boolean = true) {
        if (pushNewScope) scopes.addLast(HashMap())
        try {
            for (stmt in block.statements) {
                execStmt(stmt)
            }
        } finally {
            if (pushNewScope && scopes.isNotEmpty()) scopes.removeLast()
        }
    }

    private fun execStmt(stmt: CStmt) {
        checkLimits(stmt.line)
        when (stmt) {
            is CStmt.Block -> execBlock(stmt, pushNewScope = true)
            is CStmt.VarDecls -> {
                val current = scopes.last()
                for (decl in stmt.decls) {
                    val staticKey = if (decl.isStatic) "${decl.line}:${decl.name}" else null
                    declareVarInScope(decl, current, staticKey)
                }
            }
            is CStmt.ExprStmt -> stmt.expr?.let { evalExpr(it) }
            is CStmt.IfStmt -> {
                if (evalExpr(stmt.condition).isTruthy()) {
                    execStmt(stmt.thenBranch)
                } else {
                    stmt.elseBranch?.let { execStmt(it) }
                }
            }
            is CStmt.WhileStmt -> {
                while (evalExpr(stmt.condition).isTruthy()) {
                    checkLimits(stmt.line)
                    try {
                        execStmt(stmt.body)
                    } catch (_: BreakSignal) {
                        break
                    } catch (_: ContinueSignal) {
                        continue
                    }
                }
            }
            is CStmt.DoWhileStmt -> {
                do {
                    checkLimits(stmt.line)
                    try {
                        execStmt(stmt.body)
                    } catch (_: BreakSignal) {
                        break
                    } catch (_: ContinueSignal) {
                        // Proceed directly to condition check
                    }
                } while (evalExpr(stmt.condition).isTruthy())
            }
            is CStmt.ForStmt -> {
                scopes.addLast(HashMap())
                try {
                    stmt.initDecl?.let { execStmt(it) }
                    stmt.initExpr?.let { evalExpr(it) }
                    while (stmt.condition == null || evalExpr(stmt.condition).isTruthy()) {
                        checkLimits(stmt.line)
                        try {
                            execStmt(stmt.body)
                        } catch (_: BreakSignal) {
                            break
                        } catch (_: ContinueSignal) {
                            // Fall through to step
                        }
                        stmt.step?.let { evalExpr(it) }
                    }
                } finally {
                    if (scopes.isNotEmpty()) scopes.removeLast()
                }
            }
            is CStmt.SwitchStmt -> {
                val target = evalExpr(stmt.expr).toLong()
                var matchIdx = -1
                var defaultIdx = -1
                for (i in stmt.cases.indices) {
                    val c = stmt.cases[i]
                    if (c.valueExpr == null) {
                        defaultIdx = i
                    } else if (evalExpr(c.valueExpr).toLong() == target) {
                        matchIdx = i
                        break
                    }
                }
                val startIdx = if (matchIdx >= 0) matchIdx else defaultIdx
                if (startIdx >= 0) {
                    try {
                        for (i in startIdx until stmt.cases.size) {
                            for (s in stmt.cases[i].statements) {
                                execStmt(s)
                            }
                        }
                    } catch (_: BreakSignal) {
                        // Normal switch break
                    }
                }
            }
            is CStmt.BreakStmt -> throw BreakSignal
            is CStmt.ContinueStmt -> throw ContinueSignal
            is CStmt.ReturnStmt -> {
                val retVal = stmt.value?.let { evalExpr(it) } ?: CValue.VOID
                throw ReturnSignal(retVal)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Expressions & LValue Evaluation
    // -------------------------------------------------------------------------

    private fun evalLValue(expr: CExpr): CPlace = when (expr) {
        is CExpr.Ident -> {
            lookupVar(expr.name)
                ?: throw CCompileException(expr.line, 1, "'${expr.name}' undeclared")
        }
        is CExpr.Unary -> {
            if (expr.op != "*") throw CRuntimeException(expr.line, "Expression is not assignable")
            val ptr = evalExpr(expr.operand)
            val base = (ptr.type as? CType.Pointer)?.base ?: CType.Int32
            CPlace(ptr.ptrAddr, base)
        }
        is CExpr.Index -> {
            val baseVal = evalExpr(expr.target)
            val idx = evalExpr(expr.index).toInt()
            val elemType = when (val t = baseVal.type) {
                is CType.Pointer -> t.base
                is CType.Array -> t.element
                else -> throw CRuntimeException(expr.line, "Subscripted value is neither array nor pointer")
            }
            val elemAddr = baseVal.ptrAddr + idx * sizeOfType(elemType, expr.line)
            CPlace(elemAddr, elemType)
        }
        is CExpr.Member -> {
            val (structAddr, structType) = if (expr.isPointer) {
                val ptr = evalExpr(expr.target)
                val targetType = (ptr.type as? CType.Pointer)?.base as? CType.Struct
                    ?: throw CRuntimeException(expr.line, "Member access '->${expr.field}' on non-struct pointer")
                ptr.ptrAddr to targetType
            } else {
                val place = evalLValue(expr.target)
                val targetType = place.type as? CType.Struct
                    ?: throw CRuntimeException(expr.line, "Member access '.${expr.field}' on non-struct value")
                place.addr to targetType
            }
            val layout = structLayouts[structType.name]
                ?: program.structs[structType.name]?.let { computeStructLayout(it) }
                ?: throw CRuntimeException(expr.line, "Unknown struct '${structType.name}'")
            val fieldLayout = layout.fields[expr.field]
                ?: throw CCompileException(expr.line, 1, "'struct ${structType.name}' has no member named '${expr.field}'")
            CPlace(structAddr + fieldLayout.offset, fieldLayout.type)
        }
        else -> throw CRuntimeException(expr.line, "lvalue required as operand")
    }

    private fun evalExpr(expr: CExpr): CValue {
        checkLimits(expr.line)
        return when (expr) {
            is CExpr.IntLit -> CValue(expr.type, intVal = expr.value)
            is CExpr.FloatLit -> CValue(if (expr.isFloat32) CType.Float32 else CType.Float64, floatVal = expr.value)
            is CExpr.CharLit -> CValue(CType.Int32, intVal = expr.value.toLong())
            is CExpr.StringLit -> CValue.ptr(mem.internString(expr.value), CType.Char)
            is CExpr.Ident -> {
                program.enumConstants[expr.name]?.let { return CValue(CType.Int32, intVal = it) }
                when (expr.name) {
                    "stdin" -> return CValue.ptr(1, CType.Void)
                    "stdout" -> return CValue.ptr(2, CType.Void)
                    "stderr" -> return CValue.ptr(3, CType.Void)
                }
                val place = lookupVar(expr.name)
                    ?: throw CCompileException(expr.line, 1, "'${expr.name}' undeclared")
                if (place.type is CType.Array) {
                    // Decay array to pointer to first element
                    CValue.ptr(place.addr, place.type.element)
                } else {
                    readFromMemory(place.addr, place.type, expr.line)
                }
            }
            is CExpr.Unary -> evalUnary(expr)
            is CExpr.Postfix -> evalPostfix(expr)
            is CExpr.Binary -> evalBinary(expr)
            is CExpr.Assign -> evalAssign(expr)
            is CExpr.Ternary -> {
                if (evalExpr(expr.cond).isTruthy()) evalExpr(expr.thenExpr) else evalExpr(expr.elseExpr)
            }
            is CExpr.Cast -> evalExpr(expr.operand).castTo(expr.targetType)
            is CExpr.SizeofType -> CValue(CType.ULong64, intVal = sizeOfType(expr.targetType, expr.line).toLong())
            is CExpr.SizeofExpr -> {
                val sz = when (val op = expr.operand) {
                    is CExpr.Ident -> {
                        val place = lookupVar(op.name)
                        if (place != null) sizeOfType(place.type, expr.line)
                        else sizeOfType(evalExpr(op).type, expr.line)
                    }
                    is CExpr.StringLit -> op.value.toByteArray(Charsets.UTF_8).size + 1
                    else -> sizeOfType(evalExpr(op).type, expr.line)
                }
                CValue(CType.ULong64, intVal = sz.toLong())
            }
            is CExpr.Index -> {
                val place = evalLValue(expr)
                if (place.type is CType.Array) {
                    CValue.ptr(place.addr, place.type.element)
                } else {
                    readFromMemory(place.addr, place.type, expr.line)
                }
            }
            is CExpr.Member -> {
                val place = evalLValue(expr)
                if (place.type is CType.Array) {
                    CValue.ptr(place.addr, place.type.element)
                } else {
                    readFromMemory(place.addr, place.type, expr.line)
                }
            }
            is CExpr.Comma -> {
                evalExpr(expr.left)
                evalExpr(expr.right)
            }
            is CExpr.Call -> evalCall(expr)
        }
    }

    private fun evalUnary(expr: CExpr.Unary): CValue = when (expr.op) {
        "+" -> evalExpr(expr.operand)
        "-" -> {
            val v = evalExpr(expr.operand)
            if (v.type.isFloating) CValue(v.type, floatVal = -v.floatVal)
            else CValue(if (v.type == CType.Long64 || v.type == CType.ULong64) CType.Long64 else CType.Int32, intVal = -v.toLong())
        }
        "!" -> CValue.intVal(if (evalExpr(expr.operand).isTruthy()) 0 else 1)
        "~" -> {
            val v = evalExpr(expr.operand)
            CValue(v.type, intVal = v.toLong().inv()).castTo(v.type)
        }
        "&" -> {
            val place = evalLValue(expr.operand)
            val ptrBase = if (place.type is CType.Array) place.type.element else place.type
            CValue.ptr(place.addr, ptrBase)
        }
        "*" -> {
            val ptr = evalExpr(expr.operand)
            val base = (ptr.type as? CType.Pointer)?.base ?: CType.Int32
            readFromMemory(ptr.ptrAddr, base, expr.line)
        }
        "++", "--" -> {
            val place = evalLValue(expr.operand)
            val cur = readFromMemory(place.addr, place.type, expr.line)
            val delta = if (expr.op == "++") 1L else -1L
            val next = stepValue(cur, delta, expr.line)
            writeToMemory(place.addr, place.type, next, expr.line)
            next
        }
        else -> throw CRuntimeException(expr.line, "Unsupported unary operator '${expr.op}'")
    }

    private fun evalPostfix(expr: CExpr.Postfix): CValue {
        val place = evalLValue(expr.operand)
        val old = readFromMemory(place.addr, place.type, expr.line)
        val delta = if (expr.op == "++") 1L else -1L
        val next = stepValue(old, delta, expr.line)
        writeToMemory(place.addr, place.type, next, expr.line)
        return old
    }

    private fun stepValue(cur: CValue, delta: Long, line: Int): CValue = when {
        cur.type is CType.Pointer -> {
            val stride = sizeOfType(cur.type.base, line)
            CValue(cur.type, ptrAddr = cur.ptrAddr + (delta.toInt() * stride))
        }
        cur.type.isFloating -> CValue(cur.type, floatVal = cur.floatVal + delta)
        else -> CValue(cur.type, intVal = cur.intVal + delta).castTo(cur.type)
    }

    private fun evalAssign(expr: CExpr.Assign): CValue {
        val place = evalLValue(expr.target)
        val rhs = evalExpr(expr.value)
        val result = if (expr.op == "=") {
            rhs.castTo(place.type)
        } else {
            val cur = readFromMemory(place.addr, place.type, expr.line)
            val binOp = expr.op.removeSuffix("=")
            computeBinary(binOp, cur, rhs, expr.line).castTo(place.type)
        }
        writeToMemory(place.addr, place.type, result, expr.line)
        return result
    }

    private fun evalBinary(expr: CExpr.Binary): CValue {
        // Short-circuit logical operators
        if (expr.op == "&&") {
            if (!evalExpr(expr.left).isTruthy()) return CValue.intVal(0)
            return CValue.intVal(if (evalExpr(expr.right).isTruthy()) 1 else 0)
        }
        if (expr.op == "||") {
            if (evalExpr(expr.left).isTruthy()) return CValue.intVal(1)
            return CValue.intVal(if (evalExpr(expr.right).isTruthy()) 1 else 0)
        }
        val left = evalExpr(expr.left)
        val right = evalExpr(expr.right)
        return computeBinary(expr.op, left, right, expr.line)
    }

    private fun computeBinary(op: String, l: CValue, r: CValue, line: Int): CValue {
        // Pointer arithmetic
        if (l.type is CType.Pointer && r.type.isInteger && (op == "+" || op == "-")) {
            val stride = sizeOfType(l.type.base, line)
            val offset = r.toInt() * stride
            val newAddr = if (op == "+") l.ptrAddr + offset else l.ptrAddr - offset
            return CValue(l.type, ptrAddr = newAddr)
        }
        if (l.type.isInteger && r.type is CType.Pointer && op == "+") {
            val stride = sizeOfType(r.type.base, line)
            return CValue(r.type, ptrAddr = r.ptrAddr + l.toInt() * stride)
        }
        if (l.type is CType.Pointer && r.type is CType.Pointer && op == "-") {
            val stride = max(1, sizeOfType(l.type.base, line))
            return CValue.longVal(((l.ptrAddr - r.ptrAddr) / stride).toLong())
        }
        if (l.type is CType.Pointer || r.type is CType.Pointer) {
            val la = if (l.type is CType.Pointer) l.ptrAddr.toLong() else l.toLong()
            val ra = if (r.type is CType.Pointer) r.ptrAddr.toLong() else r.toLong()
            return when (op) {
                "==" -> CValue.intVal(if (la == ra) 1 else 0)
                "!=" -> CValue.intVal(if (la != ra) 1 else 0)
                "<" -> CValue.intVal(if (la < ra) 1 else 0)
                "<=" -> CValue.intVal(if (la <= ra) 1 else 0)
                ">" -> CValue.intVal(if (la > ra) 1 else 0)
                ">=" -> CValue.intVal(if (la >= ra) 1 else 0)
                else -> throw CRuntimeException(line, "Invalid pointer operation '$op'")
            }
        }

        // Floating-point arithmetic
        if (l.type.isFloating || r.type.isFloating) {
            val ld = l.toDouble()
            val rd = r.toDouble()
            val resType = if (l.type == CType.Float64 || r.type == CType.Float64) CType.Float64 else CType.Float32
            return when (op) {
                "+" -> CValue(resType, floatVal = ld + rd).castTo(resType)
                "-" -> CValue(resType, floatVal = ld - rd).castTo(resType)
                "*" -> CValue(resType, floatVal = ld * rd).castTo(resType)
                "/" -> {
                    if (rd == 0.0) throw CRuntimeException(line, "Floating-point division by zero", signal = "SIGFPE")
                    CValue(resType, floatVal = ld / rd).castTo(resType)
                }
                "==" -> CValue.intVal(if (ld == rd) 1 else 0)
                "!=" -> CValue.intVal(if (ld != rd) 1 else 0)
                "<" -> CValue.intVal(if (ld < rd) 1 else 0)
                "<=" -> CValue.intVal(if (ld <= rd) 1 else 0)
                ">" -> CValue.intVal(if (ld > rd) 1 else 0)
                ">=" -> CValue.intVal(if (ld >= rd) 1 else 0)
                else -> throw CRuntimeException(line, "Invalid operator '$op' for floating-point operands")
            }
        }

        // Integer arithmetic
        val li = l.toLong()
        val ri = r.toLong()
        val resType = promoteIntType(l.type, r.type)
        return when (op) {
            "+" -> CValue(resType, intVal = li + ri).castTo(resType)
            "-" -> CValue(resType, intVal = li - ri).castTo(resType)
            "*" -> CValue(resType, intVal = li * ri).castTo(resType)
            "/" -> {
                if (ri == 0L) throw CRuntimeException(line, "Division by zero at line $line", signal = "SIGFPE")
                CValue(resType, intVal = li / ri).castTo(resType)
            }
            "%" -> {
                if (ri == 0L) throw CRuntimeException(line, "Modulo by zero at line $line", signal = "SIGFPE")
                CValue(resType, intVal = li % ri).castTo(resType)
            }
            "&" -> CValue(resType, intVal = li and ri).castTo(resType)
            "|" -> CValue(resType, intVal = li or ri).castTo(resType)
            "^" -> CValue(resType, intVal = li xor ri).castTo(resType)
            "<<" -> CValue(resType, intVal = li shl ri.toInt()).castTo(resType)
            ">>" -> CValue(resType, intVal = if (resType.isUnsigned) li ushr ri.toInt() else li shr ri.toInt()).castTo(resType)
            "==" -> CValue.intVal(if (li == ri) 1 else 0)
            "!=" -> CValue.intVal(if (li != ri) 1 else 0)
            "<" -> CValue.intVal(if (li < ri) 1 else 0)
            "<=" -> CValue.intVal(if (li <= ri) 1 else 0)
            ">" -> CValue.intVal(if (li > ri) 1 else 0)
            ">=" -> CValue.intVal(if (li >= ri) 1 else 0)
            else -> throw CRuntimeException(line, "Unsupported binary operator '$op'")
        }
    }

    private fun promoteIntType(a: CType, b: CType): CType = when {
        a == CType.ULong64 || b == CType.ULong64 -> CType.ULong64
        a == CType.Long64 || b == CType.Long64 -> CType.Long64
        a == CType.UInt32 || b == CType.UInt32 -> CType.UInt32
        else -> CType.Int32
    }

    // -------------------------------------------------------------------------
    // Function Calls (User & Standard Library)
    // -------------------------------------------------------------------------

    private fun evalCall(call: CExpr.Call): CValue {
        val evalArgs = call.args.map { evalExpr(it) }
        functionsByName[call.name]?.let { fn ->
            return callUserFunction(fn, evalArgs, call.line)
        }
        return callBuiltin(call.name, evalArgs, call.line)
    }

    private fun callUserFunction(fn: CFuncDef, args: List<CValue>, line: Int): CValue {
        callDepth++
        if (callDepth > MAX_CALL_DEPTH) {
            throw CRuntimeException(line, "Stack overflow: exceeded max recursion depth ($MAX_CALL_DEPTH)", signal = "SIGSEGV")
        }
        val frame = HashMap<String, CPlace>()
        scopes.addLast(frame)
        try {
            for (i in fn.params.indices) {
                val param = fn.params[i]
                // Handle 2D array parameter decay like `int a[][10]`
                val paramType = if (param.arrayDimExprs.size >= 2 && param.type is CType.Pointer) {
                    val innerArray = resolveArrayType(
                        base = param.type.base,
                        dimExprs = param.arrayDimExprs.drop(1),
                        line = param.line
                    )
                    CType.Pointer(innerArray)
                } else {
                    param.type
                }
                val size = sizeOfType(paramType, param.line)
                val addr = mem.alloc(size, zeroInit = true, line = param.line)
                frame[param.name] = CPlace(addr, paramType)
                if (i < args.size) {
                    writeToMemory(addr, paramType, args[i], line)
                }
            }
            execBlock(fn.body, pushNewScope = false)
            return if (fn.returnType == CType.Void) CValue.VOID else CValue.intVal(0).castTo(fn.returnType)
        } catch (ret: ReturnSignal) {
            return if (fn.returnType == CType.Void) CValue.VOID else ret.value.castTo(fn.returnType)
        } finally {
            if (scopes.isNotEmpty()) scopes.removeLast()
            callDepth--
        }
    }

    private fun callBuiltin(name: String, args: List<CValue>, line: Int): CValue {
        fun arg(i: Int): CValue = args.getOrNull(i) ?: CValue.intVal(0)
        fun argD(i: Int): Double = arg(i).toDouble()
        fun argI(i: Int): Int = arg(i).toInt()
        fun argL(i: Int): Long = arg(i).toLong()
        fun argPtr(i: Int): Int = arg(i).ptrAddr

        return when (name) {
            // --- stdio.h ---
            "printf" -> {
                val fmt = mem.readCString(argPtr(0), line)
                val formatted = formatPrintf(fmt, args.drop(1), line)
                stdout.append(formatted)
                CValue.intVal(formatted.length)
            }
            "fprintf" -> {
                val streamPtr = argPtr(0)
                val fmt = mem.readCString(argPtr(1), line)
                val formatted = formatPrintf(fmt, args.drop(2), line)
                if (streamPtr == 3) stderr.append(formatted) else stdout.append(formatted)
                CValue.intVal(formatted.length)
            }
            "sprintf" -> {
                val dst = argPtr(0)
                val fmt = mem.readCString(argPtr(1), line)
                val formatted = formatPrintf(fmt, args.drop(2), line)
                mem.writeCString(dst, formatted, line)
                CValue.intVal(formatted.length)
            }
            "snprintf" -> {
                val dst = argPtr(0)
                val maxLen = argI(1)
                val fmt = mem.readCString(argPtr(2), line)
                val formatted = formatPrintf(fmt, args.drop(3), line)
                if (maxLen > 0) mem.writeCString(dst, formatted, line, maxBytes = maxLen)
                CValue.intVal(formatted.length)
            }
            "scanf" -> {
                val fmt = mem.readCString(argPtr(0), line)
                CValue.intVal(executeScanf(stdin, fmt, args.drop(1), line))
            }
            "sscanf" -> {
                val src = mem.readCString(argPtr(0), line)
                val fmt = mem.readCString(argPtr(1), line)
                CValue.intVal(executeScanf(CStdinReader(src), fmt, args.drop(2), line))
            }
            "puts" -> {
                val s = mem.readCString(argPtr(0), line)
                stdout.append(s).append('\n')
                CValue.intVal(s.length + 1)
            }
            "fputs" -> {
                val s = mem.readCString(argPtr(0), line)
                val streamPtr = argPtr(1)
                if (streamPtr == 3) stderr.append(s) else stdout.append(s)
                CValue.intVal(s.length)
            }
            "putchar" -> {
                val ch = argI(0) and 0xFF
                stdout.append(ch.toChar())
                CValue.intVal(ch)
            }
            "getchar", "getch", "getche" -> {
                val ch = stdin.readChar()
                CValue.intVal(ch)
            }
            "gets" -> {
                val dst = argPtr(0)
                val str = stdin.readLine(maxChars = 65535, keepNewline = false)
                if (str == null) CValue.ptr(0, CType.Char)
                else {
                    mem.writeCString(dst, str, line)
                    CValue.ptr(dst, CType.Char)
                }
            }
            "fgets" -> {
                val dst = argPtr(0)
                val maxSize = argI(1)
                val str = stdin.readLine(maxChars = max(0, maxSize - 1), keepNewline = true)
                if (str == null) CValue.ptr(0, CType.Char)
                else {
                    mem.writeCString(dst, str, line, maxBytes = maxSize)
                    CValue.ptr(dst, CType.Char)
                }
            }
            "fflush", "clrscr" -> CValue.intVal(0)
            "perror" -> {
                val prefix = if (args.isNotEmpty() && argPtr(0) != 0) mem.readCString(argPtr(0), line) else ""
                if (prefix.isNotEmpty()) stderr.append(prefix).append(": ")
                stderr.append("error\n")
                CValue.VOID
            }

            // --- stdlib.h ---
            "malloc" -> {
                val sz = argI(0)
                CValue.ptr(mem.alloc(sz, zeroInit = false, line = line), CType.Void)
            }
            "calloc" -> {
                val count = argI(0)
                val elemSz = argI(1)
                CValue.ptr(mem.alloc(max(1, count * elemSz), zeroInit = true, line = line), CType.Void)
            }
            "realloc" -> {
                val oldPtr = argPtr(0)
                val newSz = argI(1)
                CValue.ptr(mem.realloc(oldPtr, newSz, line), CType.Void)
            }
            "free" -> {
                mem.free(argPtr(0))
                CValue.VOID
            }
            "abs" -> CValue.intVal(abs(argI(0)))
            "labs", "llabs" -> CValue.longVal(abs(argL(0)))
            "atoi" -> {
                val s = mem.readCString(argPtr(0), line).trimStart()
                val m = Regex("""^[+-]?\d+""").find(s)?.value
                CValue.intVal(m?.toLongOrNull()?.toInt() ?: 0)
            }
            "atol", "atoll" -> {
                val s = mem.readCString(argPtr(0), line).trimStart()
                val m = Regex("""^[+-]?\d+""").find(s)?.value
                CValue.longVal(m?.toLongOrNull() ?: 0L)
            }
            "atof", "strtod" -> {
                val s = mem.readCString(argPtr(0), line).trimStart()
                val m = Regex("""^[+-]?(\d+(\.\d*)?|\.\d+)([eE][+-]?\d+)?""").find(s)?.value
                CValue.doubleVal(m?.toDoubleOrNull() ?: 0.0)
            }
            "strtol" -> {
                val s = mem.readCString(argPtr(0), line).trimStart()
                val base = if (args.size >= 3) argI(2) else 10
                val actualBase = if (base == 0) {
                    when {
                        s.startsWith("0x", true) -> 16
                        s.startsWith("0") -> 8
                        else -> 10
                    }
                } else base.coerceIn(2, 36)
                val clean = if (actualBase == 16) s.removePrefix("0x").removePrefix("0X") else s
                val num = clean.takeWhile { it == '+' || it == '-' || it.isLetterOrDigit() }.toLongOrNull(actualBase) ?: 0L
                CValue.longVal(num)
            }
            "srand" -> {
                randState = argL(0)
                CValue.VOID
            }
            "rand" -> {
                randState = randState * 1103515245L + 12345L
                CValue.intVal(((randState ushr 16) and 0x7FFFL).toInt())
            }
            "exit" -> throw ExitSignal(argI(0))

            // --- string.h ---
            "strlen" -> CValue(CType.ULong64, intVal = mem.readCString(argPtr(0), line).length.toLong())
            "strcpy" -> {
                val dst = argPtr(0)
                val src = mem.readCString(argPtr(1), line)
                mem.writeCString(dst, src, line)
                CValue.ptr(dst, CType.Char)
            }
            "strncpy" -> {
                val dst = argPtr(0)
                val src = mem.readCString(argPtr(1), line)
                val n = max(0, argI(2))
                val bytes = src.toByteArray(Charsets.UTF_8)
                for (i in 0 until n) {
                    mem.writeByte(dst + i, if (i < bytes.size) bytes[i] else 0, line)
                }
                CValue.ptr(dst, CType.Char)
            }
            "strcat" -> {
                val dst = argPtr(0)
                val combined = mem.readCString(dst, line) + mem.readCString(argPtr(1), line)
                mem.writeCString(dst, combined, line)
                CValue.ptr(dst, CType.Char)
            }
            "strncat" -> {
                val dst = argPtr(0)
                val n = max(0, argI(2))
                val combined = mem.readCString(dst, line) + mem.readCString(argPtr(1), line).take(n)
                mem.writeCString(dst, combined, line)
                CValue.ptr(dst, CType.Char)
            }
            "strcmp" -> {
                val a = mem.readCString(argPtr(0), line)
                val b = mem.readCString(argPtr(1), line)
                CValue.intVal(a.compareTo(b))
            }
            "strncmp" -> {
                val n = max(0, argI(2))
                val a = mem.readCString(argPtr(0), line).take(n)
                val b = mem.readCString(argPtr(1), line).take(n)
                CValue.intVal(a.compareTo(b))
            }
            "strcasecmp" -> {
                val a = mem.readCString(argPtr(0), line)
                val b = mem.readCString(argPtr(1), line)
                CValue.intVal(a.compareTo(b, ignoreCase = true))
            }
            "strchr" -> {
                val baseAddr = argPtr(0)
                val s = mem.readCString(baseAddr, line)
                val target = (argI(1) and 0xFF).toChar()
                if (target == '\u0000') {
                    CValue.ptr(baseAddr + s.length, CType.Char)
                } else {
                    val idx = s.indexOf(target)
                    CValue.ptr(if (idx >= 0) baseAddr + idx else 0, CType.Char)
                }
            }
            "strrchr" -> {
                val baseAddr = argPtr(0)
                val s = mem.readCString(baseAddr, line)
                val target = (argI(1) and 0xFF).toChar()
                val idx = s.lastIndexOf(target)
                CValue.ptr(if (idx >= 0) baseAddr + idx else 0, CType.Char)
            }
            "strstr" -> {
                val hayAddr = argPtr(0)
                val hay = mem.readCString(hayAddr, line)
                val needle = mem.readCString(argPtr(1), line)
                val idx = hay.indexOf(needle)
                CValue.ptr(if (idx >= 0) hayAddr + idx else 0, CType.Char)
            }
            "strrev" -> {
                val dst = argPtr(0)
                val reversed = mem.readCString(dst, line).reversed()
                mem.writeCString(dst, reversed, line)
                CValue.ptr(dst, CType.Char)
            }
            "memset" -> {
                val dst = argPtr(0)
                mem.fillBytes(dst, argI(1).toByte(), argI(2), line)
                CValue.ptr(dst, CType.Void)
            }
            "memcpy", "memmove" -> {
                val dst = argPtr(0)
                mem.copyBytes(dst, argPtr(1), argI(2), line)
                CValue.ptr(dst, CType.Void)
            }
            "memcmp" -> {
                val a = argPtr(0)
                val b = argPtr(1)
                val n = argI(2)
                var cmp = 0
                for (i in 0 until n) {
                    val ba = mem.readByte(a + i, line).toInt() and 0xFF
                    val bb = mem.readByte(b + i, line).toInt() and 0xFF
                    if (ba != bb) {
                        cmp = ba - bb
                        break
                    }
                }
                CValue.intVal(cmp)
            }

            // --- math.h ---
            "sqrt", "sqrtf" -> CValue.doubleVal(sqrt(argD(0)))
            "cbrt" -> CValue.doubleVal(cbrt(argD(0)))
            "pow", "powf" -> CValue.doubleVal(argD(0).pow(argD(1)))
            "fabs", "fabsf" -> CValue.doubleVal(abs(argD(0)))
            "sin", "sinf" -> CValue.doubleVal(sin(argD(0)))
            "cos", "cosf" -> CValue.doubleVal(cos(argD(0)))
            "tan", "tanf" -> CValue.doubleVal(tan(argD(0)))
            "asin" -> CValue.doubleVal(asin(argD(0)))
            "acos" -> CValue.doubleVal(acos(argD(0)))
            "atan" -> CValue.doubleVal(atan(argD(0)))
            "atan2" -> CValue.doubleVal(atan2(argD(0), argD(1)))
            "sinh" -> CValue.doubleVal(sinh(argD(0)))
            "cosh" -> CValue.doubleVal(cosh(argD(0)))
            "tanh" -> CValue.doubleVal(tanh(argD(0)))
            "exp" -> CValue.doubleVal(exp(argD(0)))
            "log" -> CValue.doubleVal(ln(argD(0)))
            "log10" -> CValue.doubleVal(log10(argD(0)))
            "log2" -> CValue.doubleVal(log2(argD(0)))
            "ceil", "ceilf" -> CValue.doubleVal(ceil(argD(0)))
            "floor", "floorf" -> CValue.doubleVal(floor(argD(0)))
            "round", "roundf" -> CValue.doubleVal(round(argD(0)))
            "trunc" -> CValue.doubleVal(truncate(argD(0)))
            "fmod" -> CValue.doubleVal(argD(0) % argD(1))
            "hypot" -> CValue.doubleVal(hypot(argD(0), argD(1)))
            "fmax" -> CValue.doubleVal(max(argD(0), argD(1)))
            "fmin" -> CValue.doubleVal(min(argD(0), argD(1)))

            // --- ctype.h ---
            "isalpha" -> CValue.intVal(if ((argI(0) and 0xFF).toChar().isLetter()) 1 else 0)
            "isdigit" -> CValue.intVal(if ((argI(0) and 0xFF).toChar().isDigit()) 1 else 0)
            "isalnum" -> CValue.intVal(if ((argI(0) and 0xFF).toChar().isLetterOrDigit()) 1 else 0)
            "isspace" -> CValue.intVal(if ((argI(0) and 0xFF).toChar().isWhitespace()) 1 else 0)
            "isupper" -> CValue.intVal(if ((argI(0) and 0xFF).toChar() in 'A'..'Z') 1 else 0)
            "islower" -> CValue.intVal(if ((argI(0) and 0xFF).toChar() in 'a'..'z') 1 else 0)
            "isxdigit" -> {
                val c = (argI(0) and 0xFF).toChar()
                CValue.intVal(if (c.isDigit() || c in 'a'..'f' || c in 'A'..'F') 1 else 0)
            }
            "ispunct" -> {
                val c = (argI(0) and 0xFF).toChar()
                CValue.intVal(if (c.code in 33..126 && !c.isLetterOrDigit()) 1 else 0)
            }
            "isprint" -> CValue.intVal(if ((argI(0) and 0xFF) in 32..126) 1 else 0)
            "iscntrl" -> {
                val v = argI(0) and 0xFF
                CValue.intVal(if (v < 32 || v == 127) 1 else 0)
            }
            "toupper" -> CValue.intVal((argI(0) and 0xFF).toChar().uppercaseChar().code)
            "tolower" -> CValue.intVal((argI(0) and 0xFF).toChar().lowercaseChar().code)

            // --- time.h ---
            "time" -> {
                val sec = System.currentTimeMillis() / 1000L
                val outPtr = argPtr(0)
                if (outPtr != 0) mem.writeLong(outPtr, sec, line)
                CValue.longVal(sec)
            }
            "clock" -> CValue.longVal((System.nanoTime() - startNs) / 1_000L)

            else -> throw CCompileException(line, 1, "implicit declaration of unknown function '$name'")
        }
    }

    // -------------------------------------------------------------------------
    // printf Formatter
    // -------------------------------------------------------------------------

    private fun formatPrintf(fmt: String, args: List<CValue>, line: Int): String {
        val sb = StringBuilder(fmt.length + 16)
        var i = 0
        var argIdx = 0
        val n = fmt.length

        while (i < n) {
            val ch = fmt[i]
            if (ch != '%') {
                sb.append(ch)
                i++
                continue
            }
            if (i + 1 < n && fmt[i + 1] == '%') {
                sb.append('%')
                i += 2
                continue
            }

            var j = i + 1
            var leftAlign = false
            var plusSign = false
            var spaceSign = false
            var zeroPad = false
            var altForm = false

            while (j < n && fmt[j] in "-+ 0#") {
                when (fmt[j]) {
                    '-' -> leftAlign = true
                    '+' -> plusSign = true
                    ' ' -> spaceSign = true
                    '0' -> zeroPad = true
                    '#' -> altForm = true
                }
                j++
            }

            var width = -1
            if (j < n && fmt[j] == '*') {
                width = args.getOrNull(argIdx++)?.toInt() ?: 0
                if (width < 0) {
                    leftAlign = true
                    width = -width
                }
                j++
            } else {
                val wStart = j
                while (j < n && fmt[j].isDigit()) j++
                if (j > wStart) width = fmt.substring(wStart, j).toIntOrNull() ?: -1
            }

            var precision = -1
            if (j < n && fmt[j] == '.') {
                j++
                if (j < n && fmt[j] == '*') {
                    precision = args.getOrNull(argIdx++)?.toInt() ?: 0
                    j++
                } else {
                    val pStart = j
                    while (j < n && fmt[j].isDigit()) j++
                    precision = if (j > pStart) fmt.substring(pStart, j).toIntOrNull() ?: 0 else 0
                }
            }

            var lengthMod = ""
            while (j < n && fmt[j] in "hlLzjt") {
                lengthMod += fmt[j]
                j++
            }

            if (j >= n) {
                sb.append(fmt.substring(i))
                break
            }

            val spec = fmt[j]
            i = j + 1
            val v = args.getOrNull(argIdx++) ?: CValue.intVal(0)

            val raw = when (spec) {
                'd', 'i' -> {
                    val num = when {
                        lengthMod.contains("l") -> v.toLong()
                        lengthMod == "hh" -> v.toLong().toByte().toLong()
                        lengthMod == "h" -> v.toLong().toShort().toLong()
                        else -> v.toInt().toLong()
                    }
                    val sign = when {
                        num < 0 -> "-"
                        plusSign -> "+"
                        spaceSign -> " "
                        else -> ""
                    }
                    val digits = if (num == Long.MIN_VALUE) "9223372036854775808" else abs(num).toString()
                    val precDigits = if (precision > digits.length) digits.padStart(precision, '0') else digits
                    applyPad(sign, precDigits, width, leftAlign, zeroPad && precision < 0)
                }
                'u' -> {
                    val uStr = if (lengthMod.contains("l")) {
                        v.toLong().toULong().toString()
                    } else {
                        (v.toLong() and 0xFFFFFFFFL).toString()
                    }
                    val precDigits = if (precision > uStr.length) uStr.padStart(precision, '0') else uStr
                    applyPad("", precDigits, width, leftAlign, zeroPad && precision < 0)
                }
                'x', 'X' -> {
                    val uVal = if (lengthMod.contains("l")) v.toLong().toULong() else (v.toLong() and 0xFFFFFFFFL).toULong()
                    var hex = uVal.toString(16)
                    if (spec == 'X') hex = hex.uppercase(Locale.US)
                    val prefix = if (altForm && uVal != 0UL) (if (spec == 'X') "0X" else "0x") else ""
                    val precHex = if (precision > hex.length) hex.padStart(precision, '0') else hex
                    applyPad(prefix, precHex, width, leftAlign, zeroPad && precision < 0)
                }
                'o' -> {
                    val uVal = if (lengthMod.contains("l")) v.toLong().toULong() else (v.toLong() and 0xFFFFFFFFL).toULong()
                    val oct = uVal.toString(8)
                    val prefix = if (altForm && !oct.startsWith("0")) "0" else ""
                    applyPad(prefix, oct, width, leftAlign, zeroPad && precision < 0)
                }
                'f', 'F', 'e', 'E', 'g', 'G' -> {
                    val d = v.toDouble()
                    val prec = if (precision >= 0) precision else 6
                    val javaFmt = buildString {
                        append('%')
                        if (leftAlign) append('-')
                        if (plusSign) append('+')
                        if (spaceSign) append(' ')
                        if (zeroPad && !leftAlign) append('0')
                        if (altForm) append('#')
                        if (width > 0) append(width)
                        append('.').append(prec)
                        append(if (spec == 'F') 'f' else spec)
                    }
                    runCatching { String.format(Locale.US, javaFmt, d) }.getOrElse { d.toString() }
                }
                'c' -> {
                    val s = (v.toInt() and 0xFF).toChar().toString()
                    applyPad("", s, width, leftAlign, false)
                }
                's' -> {
                    var s = mem.readCString(v.ptrAddr, line)
                    if (precision >= 0 && s.length > precision) s = s.substring(0, precision)
                    applyPad("", s, width, leftAlign, false)
                }
                'p' -> {
                    val addrStr = if (v.ptrAddr == 0) "(nil)" else "0x${(v.ptrAddr.toLong() and 0xFFFFFFFFL).toString(16)}"
                    applyPad("", addrStr, width, leftAlign, false)
                }
                else -> "%$spec"
            }
            sb.append(raw)
        }
        return sb.toString()
    }

    private fun applyPad(prefix: String, body: String, width: Int, leftAlign: Boolean, zeroPad: Boolean): String {
        val totalLen = prefix.length + body.length
        if (width <= totalLen) return prefix + body
        val padCount = width - totalLen
        return when {
            leftAlign -> prefix + body + " ".repeat(padCount)
            zeroPad -> prefix + "0".repeat(padCount) + body
            else -> " ".repeat(padCount) + prefix + body
        }
    }

    // -------------------------------------------------------------------------
    // scanf Parser
    // -------------------------------------------------------------------------

    private fun executeScanf(reader: CStdinReader, fmt: String, argPtrs: List<CValue>, line: Int): Int {
        var i = 0
        var argIdx = 0
        var matched = 0
        val n = fmt.length

        while (i < n) {
            val ch = fmt[i]
            if (ch.isWhitespace()) {
                reader.skipWhitespace()
                i++
                continue
            }
            if (ch != '%') {
                if (reader.isEof()) {
                    reader.exhaustedOnRead = true
                    return if (matched == 0) -1 else matched
                }
                if (reader.readChar() != ch.code) break
                i++
                continue
            }
            if (i + 1 < n && fmt[i + 1] == '%') {
                if (reader.readChar() != '%'.code) break
                i += 2
                continue
            }

            var j = i + 1
            val suppress = if (j < n && fmt[j] == '*') { j++; true } else false
            val wStart = j
            while (j < n && fmt[j].isDigit()) j++
            val maxWidth = if (j > wStart) fmt.substring(wStart, j).toIntOrNull() ?: Int.MAX_VALUE else Int.MAX_VALUE

            var lengthMod = ""
            while (j < n && fmt[j] in "hlLzjt") {
                lengthMod += fmt[j]
                j++
            }
            if (j >= n) break

            val spec = fmt[j]
            i = j + 1

            // Scanset %[...] or %[^...]
            if (spec == '[') {
                val negated = if (i < n && fmt[i] == '^') { i++; true } else false
                val setStart = i
                if (i < n && fmt[i] == ']') i++
                while (i < n && fmt[i] != ']') i++
                val specChars = fmt.substring(setStart, i)
                if (i < n && fmt[i] == ']') i++
                val scanned = reader.readScanset(specChars, negated, maxWidth) ?: break
                if (!suppress) {
                    val dst = argPtrs.getOrNull(argIdx++)?.ptrAddr ?: break
                    mem.writeCString(dst, scanned, line)
                    matched++
                }
                continue
            }

            val dstArg = if (suppress) null else argPtrs.getOrNull(argIdx++)

            when (spec) {
                'd', 'i', 'u', 'x', 'X', 'o' -> {
                    val base = when (spec) {
                        'x', 'X' -> 16
                        'o' -> 8
                        else -> 10
                    }
                    val token = reader.readIntegerToken(base, maxWidth)
                    if (token == null) {
                        return if (matched == 0 && reader.isEof()) -1 else matched
                    }
                    val parsed = token.toLongOrNull(base) ?: 0L
                    if (!suppress && dstArg != null) {
                        val destType = resolveScanfIntType(dstArg.type, lengthMod, spec == 'u')
                        writeToMemory(dstArg.ptrAddr, destType, CValue(destType, intVal = parsed), line)
                        matched++
                    }
                }
                'f', 'F', 'e', 'E', 'g', 'G' -> {
                    val token = reader.readFloatToken(maxWidth)
                    if (token == null) {
                        return if (matched == 0 && reader.isEof()) -1 else matched
                    }
                    val parsed = token.toDoubleOrNull() ?: 0.0
                    if (!suppress && dstArg != null) {
                        val destType = if (lengthMod.contains("l") || lengthMod.contains("L") ||
                            (dstArg.type as? CType.Pointer)?.base == CType.Float64
                        ) CType.Float64 else CType.Float32
                        writeToMemory(dstArg.ptrAddr, destType, CValue(destType, floatVal = parsed), line)
                        matched++
                    }
                }
                's' -> {
                    val word = reader.readWord(maxWidth)
                    if (word == null) {
                        return if (matched == 0 && reader.isEof()) -1 else matched
                    }
                    if (!suppress && dstArg != null) {
                        mem.writeCString(dstArg.ptrAddr, word, line)
                        matched++
                    }
                }
                'c' -> {
                    val count = if (maxWidth == Int.MAX_VALUE) 1 else maxWidth
                    val sb = StringBuilder()
                    for (k in 0 until count) {
                        val c = reader.readChar()
                        if (c < 0) break
                        sb.append(c.toChar())
                    }
                    if (sb.isEmpty()) {
                        return if (matched == 0 && reader.isEof()) -1 else matched
                    }
                    if (!suppress && dstArg != null) {
                        for (k in sb.indices) {
                            mem.writeByte(dstArg.ptrAddr + k, sb[k].code.toByte(), line)
                        }
                        matched++
                    }
                }
                else -> break
            }
        }
        return matched
    }

    private fun resolveScanfIntType(ptrType: CType, lengthMod: String, unsigned: Boolean): CType {
        val base = (ptrType as? CType.Pointer)?.base
        if (base != null && base.isInteger) return base
        return when {
            lengthMod.contains("l") -> if (unsigned) CType.ULong64 else CType.Long64
            lengthMod == "hh" -> if (unsigned) CType.UChar else CType.Char
            lengthMod == "h" -> if (unsigned) CType.UShort else CType.Short
            else -> if (unsigned) CType.UInt32 else CType.Int32
        }
    }

    companion object {
        private const val MAX_CALL_DEPTH = 512
    }
}
