package com.example.data

data class CCodeTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val fileName: String,
    val categoryTag: String,
    val code: String,
    val sampleStdin: String = ""
)

object CodeTemplates {
    val helloWorld = CCodeTemplate(
        id = "hello_world",
        title = "Hello, World!",
        subtitle = "Clean starter program to verify GCC output",
        fileName = "main.c",
        categoryTag = "Starter",
        code = """#include <stdio.h>

int main(void) {
    printf("Hello, World!\n");
    printf("Welcome to C-Studio!\n");
    return 0;
}
""".trimIndent() + "\n"
    )

    val basicIo = CCodeTemplate(
        id = "basic_io",
        title = "Basic I/O (scanf)",
        subtitle = "Read student details & marks from stdin",
        fileName = "basic_io.c",
        categoryTag = "Input / Output",
        sampleStdin = "Rahul\n88 94 91\n",
        code = """#include <stdio.h>

int main(void) {
    char name[50];
    int m1, m2, m3;

    // Provide values in the "Input (stdin)" tab before running
    if (scanf("%49s %d %d %d", name, &m1, &m2, &m3) != 4) {
        printf("Please enter name and 3 marks in Input (stdin).\n");
        return 1;
    }

    int total = m1 + m2 + m3;
    float average = total / 3.0f;

    printf("Student : %s\n", name);
    printf("Total   : %d / 300\n", total);
    printf("Average : %.2f%%\n", average);
    return 0;
}
""".trimIndent() + "\n"
    )

    val loopsAndPatterns = CCodeTemplate(
        id = "loops_patterns",
        title = "Loops & Patterns",
        subtitle = "Nested for-loop pyramid pattern & factorial",
        fileName = "loops_patterns.c",
        categoryTag = "Control Flow",
        sampleStdin = "5\n",
        code = """#include <stdio.h>

int main(void) {
    int rows = 5;
    scanf("%d", &rows);

    printf("Star Pyramid (%d rows):\n", rows);
    for (int i = 1; i <= rows; i++) {
        for (int space = 1; space <= rows - i; space++) {
            printf(" ");
        }
        for (int star = 1; star <= (2 * i - 1); star++) {
            printf("*");
        }
        printf("\n");
    }

    long long fact = 1;
    for (int i = 1; i <= rows; i++) {
        fact *= i;
    }
    printf("\nFactorial of %d = %lld\n", rows, fact);
    return 0;
}
""".trimIndent() + "\n"
    )

    val arraysAndSorting = CCodeTemplate(
        id = "arrays_sorting",
        title = "Arrays & Bubble Sort",
        subtitle = "Find min, max, sum & sort an integer array",
        fileName = "arrays_sort.c",
        categoryTag = "Data Structures",
        sampleStdin = "6\n42 15 89 7 33 21\n",
        code = """#include <stdio.h>

int main(void) {
    int n = 0;
    if (scanf("%d", &n) != 1 || n <= 0 || n > 100) {
        printf("Enter array size (1..100) and elements in stdin.\n");
        return 1;
    }

    int arr[100];
    int sum = 0;
    for (int i = 0; i < n; i++) {
        scanf("%d", &arr[i]);
        sum += arr[i];
    }

    // Bubble Sort (Ascending)
    for (int i = 0; i < n - 1; i++) {
        for (int j = 0; j < n - i - 1; j++) {
            if (arr[j] > arr[j + 1]) {
                int temp = arr[j];
                arr[j] = arr[j + 1];
                arr[j + 1] = temp;
            }
        }
    }

    printf("Sorted Array: ");
    for (int i = 0; i < n; i++) {
        printf("%d ", arr[i]);
    }
    printf("\nMin = %d | Max = %d | Avg = %.2f\n",
           arr[0], arr[n - 1], (float)sum / n);
    return 0;
}
""".trimIndent() + "\n"
    )

    val functionsAndRecursion = CCodeTemplate(
        id = "functions_recursion",
        title = "Functions & Recursion",
        subtitle = "Modular GCD (Euclid) and Fibonacci series",
        fileName = "functions.c",
        categoryTag = "Modular C",
        sampleStdin = "8 48 18\n",
        code = """#include <stdio.h>

int gcd(int a, int b) {
    return (b == 0) ? a : gcd(b, a % b);
}

int fibonacci(int n) {
    if (n <= 1) return n;
    return fibonacci(n - 1) + fibonacci(n - 2);
}

int main(void) {
    int terms = 8, a = 48, b = 18;
    scanf("%d %d %d", &terms, &a, &b);

    printf("Fibonacci (%d terms): ", terms);
    for (int i = 0; i < terms; i++) {
        printf("%d ", fibonacci(i));
    }
    printf("\nGCD(%d, %d) = %d\n", a, b, gcd(a, b));
    return 0;
}
""".trimIndent() + "\n"
    )

    val pointersDemo = CCodeTemplate(
        id = "pointers_demo",
        title = "Pointers & Call-by-Ref",
        subtitle = "Swap values via pointers & traverse arrays",
        fileName = "pointers.c",
        categoryTag = "Memory",
        sampleStdin = "25 75\n",
        code = """#include <stdio.h>

void swap(int *x, int *y) {
    int temp = *x;
    *x = *y;
    *y = temp;
}

int main(void) {
    int a = 25, b = 75;
    scanf("%d %d", &a, &b);

    printf("Before swap: a = %d, b = %d\n", a, b);
    swap(&a, &b);
    printf("After swap : a = %d, b = %d\n", a, b);

    int nums[] = {10, 20, 30, 40, 50};
    int *ptr = nums;
    printf("\nPointer traversal:\n");
    for (int i = 0; i < 5; i++) {
        printf("*(ptr + %d) = %d  [addr: %p]\n", i, *(ptr + i), (void *)(ptr + i));
    }
    return 0;
}
""".trimIndent() + "\n"
    )

    val all: List<CCodeTemplate> = listOf(
        helloWorld,
        basicIo,
        loopsAndPatterns,
        arraysAndSorting,
        functionsAndRecursion,
        pointersDemo
    )
}
