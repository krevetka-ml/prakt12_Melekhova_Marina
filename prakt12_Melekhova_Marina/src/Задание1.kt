import kotlinx.coroutines.*
import kotlin.system.measureTimeMillis

suspend fun получитьДанные(номер: Int, данные: String): String {
    println("Начинаю загрузку данных №$номер с параметром: $данные...")
    delay(2000L)
    return "Данные из функции №$номер: $данные"
}

suspend fun нажатиеКнопки1(текст: String): String {
    delay(1000L)
    return "Результат нажатия кнопки 1: $текст"
}

suspend fun нажатиеКнопки2(число: Int): String {
    delay(1500L)
    return "Результат нажатия кнопки 2: число $число"
}

fun main() = runBlocking {
    println("ПРОГРАММА С КОРУТИНАМИ")
    println("=".repeat(40))

    var n = 0
    while (true) {
        print("Введите количество функций (целое число больше 0): ")
        try {
            n = readln().toInt()
            if (n > 0) break
            else println("Ошибка: число должно быть больше 0")
        } catch (e: NumberFormatException) {
            println("Ошибка: введите целое число")
        }
    }

    val пользовательскиеДанные = mutableListOf<String>()

    for (i in 1..n) {
        print("Введите данные для функции №$i: ")
        val данные = readln()
        пользовательскиеДанные.add(данные)
    }

    println("Запускаем $n функций параллельно...")

    val время = measureTimeMillis {
        val задачи = mutableListOf<Deferred<String>>()

        for (i in 1..n) {
            val данные = пользовательскиеДанные[i - 1]
            val задача = async {
                получитьДанные(i, данные)
            }
            задачи.add(задача)
        }

        val результаты = mutableListOf<String>()
        for (задача in задачи) {
            try {
                val результат = задача.await()
                результаты.add(результат)
            } catch (e: Exception) {
                println("Ошибка при выполнении задачи: ${e.message}")
                результаты.add("Ошибка выполнения")
            }
        }

        println("РЕЗУЛЬТАТЫ:")
        if (результаты.isEmpty()) {
            println("   Нет результатов")
        } else {
            результаты.forEach { результат ->
                println("   $результат")
            }
        }
    }

    println("Время выполнения: ${время / 1000.0} секунд")

    println("\nНажатия кнопок:")

    print("Введите текст для кнопки 1: ")
    val текстКнопки1 = readln()

    var числоКнопки2 = 0
    while (true) {
        print("Введите число для кнопки 2: ")
        try {
            числоКнопки2 = readln().toInt()
            break
        } catch (e: NumberFormatException) {
            println("Ошибка: введите целое число")
        }
    }

    val времяКнопок = measureTimeMillis {
        try {
            val задача1 = async { нажатиеКнопки1(текстКнопки1) }
            val задача2 = async { нажатиеКнопки2(числоКнопки2) }

            println(задача1.await())
            println(задача2.await())
        } catch (e: Exception) {
            println("Ошибка при нажатии кнопок: ${e.message}")
        }
    }

    println("Время выполнения нажатий: ${времяКнопок / 1000.0} секунд")
}