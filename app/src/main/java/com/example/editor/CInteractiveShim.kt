package com.example.editor

data class ParsedInteractiveOutput(
    val displayTranscript: String,
    val isWaitingForInput: Boolean
)

/**
 * Provides full VS Code / PC MinGW & College C compatibility on Linux GCC cloud compilers:
 * - Neutralizes Windows-only headers (<conio.h>, <windows.h>, <dos.h>) without shifting line numbers.
 * - Normalizes `void main()` to `int main()` cleanly on the exact same line.
 * - Implements portable MinGW/Turbo C helpers: gets(), getch(), getche(), clrscr(), fflush(stdin),
 *   strrev(), strupr(), strlwr(), and Sleep().
 * - In interactive mode, wraps scanf()/fgets()/gets()/getchar() and time() so multi-turn
 *   do/while games (like Number Guessing) and menus pause cleanly at EOF and preserve srand(time(0))
 *   across turns while keeping exact user line numbers via #line 1 "main.c".
 */
object CInteractiveShim {

    const val WAIT_SENTINEL = "__CSTUDIO_WAIT_INPUT__"
    const val ECHO_MARKER = '\u001E'

    private val WINDOWS_HEADER_REGEX = Regex(
        pattern = """^(\s*)#\s*include\s*[<"](?:conio\.h|windows\.h|dos\.h|graphics\.h)[>"](.*)$""",
        options = setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE)
    )

    private val VOID_MAIN_REGEX = Regex(
        pattern = """\bvoid\s+main\s*\("""
    )

    /**
     * Applies line-preserving PC/Windows C source normalizations so `#line 1 "main.c"`
     * matches the user's editor line numbers 1-to-1.
     */
    fun normalizePcSource(code: String): String {
        val withoutWinHeaders = WINDOWS_HEADER_REGEX.replace(code) { match ->
            "${match.groupValues[1]}/* compat header */"
        }
        return VOID_MAIN_REGEX.replace(withoutWinHeaders, "int main(")
    }

    /**
     * Wraps user C code with PC/VS Code compatibility helpers and (when interactiveSessionSeed != null)
     * turn-by-turn interactive stdin handling.
     */
    fun wrapCode(code: String, interactiveSessionSeed: Long?): String {
        val normalizedUserCode = normalizePcSource(code)
        val isInteractive = interactiveSessionSeed != null

        val shim = buildString {
            appendLine("#line 1 \"<cstudio_shim>\"")
            appendLine("#include <stdio.h>")
            appendLine("#include <stdlib.h>")
            appendLine("#include <stdarg.h>")
            appendLine("#include <string.h>")
            appendLine("#include <ctype.h>")
            appendLine("#include <math.h>")
            appendLine("#include <time.h>")

            // Portable MinGW / Windows string & console compatibility helpers
            appendLine("static char *__cs_strrev(char *str) {")
            appendLine("    if (!str) return str;")
            appendLine("    size_t i = 0, j = strlen(str);")
            appendLine("    if (j == 0) return str;")
            appendLine("    j--;")
            appendLine("    while (i < j) { char t = str[i]; str[i++] = str[j]; str[j--] = t; }")
            appendLine("    return str;")
            appendLine("}")
            appendLine("static char *__cs_strupr(char *str) {")
            appendLine("    if (!str) return str;")
            appendLine("    for (char *p = str; *p; p++) *p = (char)toupper((unsigned char)*p);")
            appendLine("    return str;")
            appendLine("}")
            appendLine("static char *__cs_strlwr(char *str) {")
            appendLine("    if (!str) return str;")
            appendLine("    for (char *p = str; *p; p++) *p = (char)tolower((unsigned char)*p);")
            appendLine("    return str;")
            appendLine("}")
            appendLine("static int __cs_fflush(FILE *stream) {")
            appendLine("    if (stream == stdin) {")
            appendLine("        int c;")
            appendLine("        while ((c = getchar()) != '\\n' && c != EOF) {}")
            appendLine("        return 0;")
            appendLine("    }")
            appendLine("    return fflush(stream);")
            appendLine("}")
            appendLine("static void __cs_clrscr(void) {}")
            appendLine("static int __cs_getch(void) { return 0; }")
            appendLine("static void __cs_sleep_ms(unsigned int ms) { (void)ms; }")

            if (isInteractive) {
                appendLine("static int __cs_input_calls = 0;")
                appendLine("static void __cs_pause_for_input(void) {")
                appendLine("    fflush(stdout);")
                appendLine("    printf(\"\\n$WAIT_SENTINEL\\n\");")
                appendLine("    fflush(stdout);")
                appendLine("    exit(0);")
                appendLine("}")
                appendLine("static time_t __cs_time(time_t *t) {")
                appendLine("    time_t v = (time_t)${interactiveSessionSeed}L;")
                appendLine("    if (t) *t = v;")
                appendLine("    return v;")
                appendLine("}")
                appendLine("static int __cs_scanf(const char *fmt, ...) {")
                appendLine("    fflush(stdout);")
                appendLine("    if (++__cs_input_calls > 200) __cs_pause_for_input();")
                appendLine("    int peek = getchar();")
                appendLine("    if (peek == EOF) __cs_pause_for_input();")
                appendLine("    ungetc(peek, stdin);")
                appendLine("    va_list ap;")
                appendLine("    va_start(ap, fmt);")
                appendLine("    int r = vscanf(fmt, ap);")
                appendLine("    va_end(ap);")
                appendLine("    if (r == EOF) __cs_pause_for_input();")
                appendLine("    if (r == 0) {")
                appendLine("        int c;")
                appendLine("        while ((c = getchar()) != '\\n' && c != EOF) {}")
                appendLine("        if (c == EOF) __cs_pause_for_input();")
                appendLine("    }")
                appendLine("    putchar(30);")
                appendLine("    fflush(stdout);")
                appendLine("    return r;")
                appendLine("}")
                appendLine("static int __cs_getchar(void) {")
                appendLine("    fflush(stdout);")
                appendLine("    if (++__cs_input_calls > 200) __cs_pause_for_input();")
                appendLine("    int c = getchar();")
                appendLine("    if (c == EOF) __cs_pause_for_input();")
                appendLine("    putchar(30);")
                appendLine("    fflush(stdout);")
                appendLine("    return c;")
                appendLine("}")
                appendLine("static char *__cs_fgets(char *s, int size, FILE *stream) {")
                appendLine("    if (stream == stdin) {")
                appendLine("        fflush(stdout);")
                appendLine("        if (++__cs_input_calls > 200) __cs_pause_for_input();")
                appendLine("        char *res = fgets(s, size, stream);")
                appendLine("        if (res == NULL) __cs_pause_for_input();")
                appendLine("        putchar(30);")
                appendLine("        fflush(stdout);")
                appendLine("        return res;")
                appendLine("    }")
                appendLine("    return fgets(s, size, stream);")
                appendLine("}")
                appendLine("static char *__cs_gets(char *s) {")
                appendLine("    fflush(stdout);")
                appendLine("    if (++__cs_input_calls > 200) __cs_pause_for_input();")
                appendLine("    char *res = fgets(s, 4096, stdin);")
                appendLine("    if (res == NULL) __cs_pause_for_input();")
                appendLine("    size_t len = strlen(s);")
                appendLine("    while (len > 0 && (s[len - 1] == '\\n' || s[len - 1] == '\\r')) s[--len] = '\\0';")
                appendLine("    putchar(30);")
                appendLine("    fflush(stdout);")
                appendLine("    return s;")
                appendLine("}")
                appendLine("#define time(t) __cs_time(t)")
                appendLine("#define scanf(...) __cs_scanf(__VA_ARGS__)")
                appendLine("#define scanf_s(...) __cs_scanf(__VA_ARGS__)")
                appendLine("#define getchar() __cs_getchar()")
                appendLine("#define fgets(s, n, f) __cs_fgets((s), (n), (f))")
                appendLine("#define gets(s) __cs_gets(s)")
            } else {
                appendLine("static char *__cs_gets(char *s) {")
                appendLine("    char *res = fgets(s, 4096, stdin);")
                appendLine("    if (!res) return NULL;")
                appendLine("    size_t len = strlen(s);")
                appendLine("    while (len > 0 && (s[len - 1] == '\\n' || s[len - 1] == '\\r')) s[--len] = '\\0';")
                appendLine("    return s;")
                appendLine("}")
                appendLine("#define gets(s) __cs_gets(s)")
                appendLine("#define scanf_s(...) scanf(__VA_ARGS__)")
            }

            appendLine("#define fflush(f) __cs_fflush(f)")
            appendLine("#define clrscr() __cs_clrscr()")
            appendLine("#define getch() __cs_getch()")
            appendLine("#define getche() __cs_getch()")
            appendLine("#define strrev(s) __cs_strrev(s)")
            appendLine("#define strupr(s) __cs_strupr(s)")
            appendLine("#define strlwr(s) __cs_strlwr(s)")
            appendLine("#define Sleep(ms) __cs_sleep_ms(ms)")
            appendLine("#line 1 \"main.c\"")
        }

        return shim + normalizedUserCode
    }

    /**
     * Parses raw stdout returned from a shimmed interactive run:
     * - Detects whether the program paused waiting for more input.
     * - Replaces ECHO_MARKER placeholders with the actual inputs typed by the user
     *   so prompts and user guesses flow naturally just like a real interactive terminal.
     */
    fun parseInteractiveOutput(
        rawStdout: String,
        submittedTurns: List<String>
    ): ParsedInteractiveOutput {
        val sentinelIndex = rawStdout.indexOf(WAIT_SENTINEL)
        val isWaiting = sentinelIndex >= 0
        val beforeSentinel = if (isWaiting) {
            rawStdout.substring(0, sentinelIndex).removeSuffix("\n")
        } else {
            rawStdout
        }

        val markerCount = beforeSentinel.count { it == ECHO_MARKER }
        if (markerCount == 0) {
            return ParsedInteractiveOutput(
                displayTranscript = beforeSentinel,
                isWaitingForInput = isWaiting
            )
        }

        val formatted = buildString(beforeSentinel.length + 32) {
            var turnIndex = 0
            for (ch in beforeSentinel) {
                if (ch == ECHO_MARKER) {
                    if (turnIndex < submittedTurns.size) {
                        append(submittedTurns[turnIndex])
                        append('\n')
                        turnIndex++
                    } else {
                        append('\n')
                    }
                } else {
                    append(ch)
                }
            }
        }

        return ParsedInteractiveOutput(
            displayTranscript = formatted,
            isWaitingForInput = isWaiting
        )
    }
}
