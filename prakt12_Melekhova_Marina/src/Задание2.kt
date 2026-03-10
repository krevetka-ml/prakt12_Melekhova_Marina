import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

data class Участник(
    val логин: String,
    val количествоРепозиториев: Int
)

fun сделатьЗапросКGitHubСинхронно(urlString: String, токен: String): String {
    var retryCount = 0
    val maxRetries = 3

    while (retryCount < maxRetries) {
        try {
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"

                if (токен.isNotBlank()) {
                    connection.setRequestProperty("Authorization", "token $токен")
                }
                connection.setRequestProperty("Accept", "application/vnd.github.v3+json")
                connection.setRequestProperty("User-Agent", "Kotlin-Coroutines-App")
                connection.connectTimeout = 10000
                connection.readTimeout = 10000

                val responseCode = connection.responseCode

                if (responseCode == 403) {
                    return "ОШИБКА: Превышен лимит запросов к API. Попробуйте позже или используйте токен"
                }

                if (responseCode == 404) {
                    return "ОШИБКА: Организация не найдена"
                }

                if (responseCode == 401) {
                    return "ОШИБКА: Неверный токен"
                }

                if (responseCode >= 400) {
                    val errorStream = connection.errorStream?.bufferedReader()?.readText() ?: ""
                    return "ОШИБКА HTTP $responseCode: $errorStream"
                }

                val text = connection.inputStream.bufferedReader().readText()
                return text
            } finally {
                connection.disconnect()
            }
        } catch (e: UnknownHostException) {
            retryCount++
            if (retryCount >= maxRetries) {
                return "ОШИБКА: Нет подключения к интернету. Проверьте соединение"
            }
            Thread.sleep(1000)
        } catch (e: SSLException) {
            return "ОШИБКА: Проблема с безопасным соединением"
        } catch (e: Exception) {
            return "ОШИБКА: ${e.message ?: "Неизвестная ошибка"}"
        }
    }

    return "ОШИБКА: Не удалось выполнить запрос после $maxRetries попыток"
}

suspend fun сделатьЗапросКGitHub(urlString: String, токен: String): String = withContext(Dispatchers.IO) {
    сделатьЗапросКGitHubСинхронно(urlString, токен)
}

fun извлечьЛогиныИзJSON(json: String): List<String> {
    if (json.startsWith("ОШИБКА")) {
        return emptyList()
    }

    val логины = mutableListOf<String>()
    try {
        val паттерн = "\"login\":\"([^\"]+)\"".toRegex()
        val совпадения = паттерн.findAll(json)
        совпадения.forEach { совпадение ->
            логины.add(совпадение.groupValues[1])
        }
    } catch (e: Exception) {
        println("Ошибка при парсинге JSON: ${e.message}")
    }
    return логины
}

fun извлечьКоличествоРепозиториев(json: String): Int {
    if (json.startsWith("ОШИБКА")) {
        return 0
    }

    try {
        val паттерн = "\"public_repos\":(\\d+)".toRegex()
        val совпадение = паттерн.find(json)
        return совпадение?.groupValues?.get(1)?.toInt() ?: 0
    } catch (e: Exception) {
        println("Ошибка при парсинге количества репозиториев: ${e.message}")
        return 0
    }
}

suspend fun загрузитьУчастниковСКорутинами(организация: String, токен: String): List<Участник> = coroutineScope {
    if (организация.isBlank()) {
        println("Ошибка: название организации не может быть пустым")
        return@coroutineScope emptyList()
    }

    val urlУчастники = "https://api.github.com/orgs/$организация/members"
    val ответ = сделатьЗапросКGitHub(urlУчастники, токен)

    if (ответ.startsWith("ОШИБКА")) {
        println(ответ)
        return@coroutineScope emptyList()
    }

    val логины = извлечьЛогиныИзJSON(ответ)

    if (логины.isEmpty()) {
        if (ответ.contains("public_repos")) {
            println("Организация '$организация' существует, но нет публичных участников")
        }
        return@coroutineScope emptyList()
    }

    println("Найдено участников: ${логины.size}")

    val участники = логины.map { логин ->
        async {
            try {
                val urlПользователь = "https://api.github.com/users/$логин"
                val ответПользователя = сделатьЗапросКGitHub(urlПользователь, токен)

                if (ответПользователя.startsWith("ОШИБКА")) {
                    println("Ошибка для пользователя $логин: $ответПользователя")
                    Участник(логин, 0)
                } else {
                    val количество = извлечьКоличествоРепозиториев(ответПользователя)
                    Участник(логин, количество)
                }
            } catch (e: Exception) {
                println("Ошибка при загрузке пользователя $логин: ${e.message}")
                Участник(логин, 0)
            }
        }
    }.awaitAll()

    return@coroutineScope участники.filter { it.логин.isNotBlank() }
}

fun загрузитьУчастниковСинхронно(организация: String, токен: String): List<Участник> {
    if (организация.isBlank()) {
        println("Ошибка: название организации не может быть пустым")
        return emptyList()
    }

    val urlУчастники = "https://api.github.com/orgs/$организация/members"
    val ответ = сделатьЗапросКGitHubСинхронно(urlУчастники, токен)

    if (ответ.startsWith("ОШИБКА")) {
        println(ответ)
        return emptyList()
    }

    val логины = извлечьЛогиныИзJSON(ответ)

    if (логины.isEmpty()) {
        if (ответ.contains("public_repos")) {
            println("Организация '$организация' существует, но нет публичных участников")
        }
        return emptyList()
    }

    println("Найдено участников: ${логины.size}")

    val участники = mutableListOf<Участник>()
    for (логин in логины) {
        try {
            val urlПользователь = "https://api.github.com/users/$логин"
            val ответПользователя = сделатьЗапросКGitHubСинхронно(urlПользователь, токен)

            if (ответПользователя.startsWith("ОШИБКА")) {
                println("Ошибка для пользователя $логин: $ответПользователя")
                участники.add(Участник(логин, 0))
            } else {
                val количество = извлечьКоличествоРепозиториев(ответПользователя)
                участники.add(Участник(логин, количество))
            }
        } catch (e: Exception) {
            println("Ошибка при загрузке пользователя $логин: ${e.message}")
            участники.add(Участник(логин, 0))
        }
    }

    return участники
}

fun показатьРезультаты(участники: List<Участник>) {
    println("=".repeat(60))
    println("ОТСОРТИРОВАННЫЙ СПИСОК УЧАСТНИКОВ")
    println("=".repeat(60))

    if (участники.isEmpty()) {
        println("Нет данных для отображения")
        return
    }

    val сортированные = участники.sortedByDescending { it.количествоРепозиториев }
    val дляПоказа = сортированные.take(20)

    дляПоказа.forEachIndexed { индекс, участник ->
        println(String.format("%2d. @%-20s %5d репозиториев",
            индекс + 1, участник.логин, участник.количествоРепозиториев))
    }

    if (сортированные.size > 20) {
        println("   ... и еще ${сортированные.size - 20} участников")
    }

    println("=".repeat(60))
}

fun main() = runBlocking {
    println("ЗАГРУЗЧИК УЧАСТНИКОВ GITHUB")
    println("=".repeat(50))

    print("Введите название организации (например: kotlin, google): ")
    val организация = readln().trim()

    print("Введите GitHub токен (или нажмите Enter для продолжения без токена): ")
    val токен = readln().trim()

    var режим = ""
    while (true) {
        println("Выберите режим:")
        println("1. Обычный (интерфейс не зависает)")
        println("2. БЛОКИРОВКА (интерфейс зависает)")
        print("Ваш выбор (1 или 2): ")

        режим = readln().trim()
        if (режим == "1" || режим == "2") {
            break
        } else {
            println("Ошибка: введите 1 или 2")
        }
    }

    println("Начинаем загрузку участников организации '$организация'...")

    when (режим) {
        "2" -> {
            println("РЕЖИМ БЛОКИРОВКИ: Интерфейс зависнет на 3 секунды...")
            Thread.sleep(3000)

            val участники = загрузитьУчастниковСинхронно(организация, токен)
            показатьРезультаты(участники)
        }
        else -> {
            println("Обычный режим: Интерфейс остается отзывчивым")

            val участники = загрузитьУчастниковСКорутинами(организация, токен)
            показатьРезультаты(участники)
        }
    }
}