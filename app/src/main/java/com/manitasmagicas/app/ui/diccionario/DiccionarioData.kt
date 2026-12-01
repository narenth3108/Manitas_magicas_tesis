package com.manitasmagicas.app.ui.diccionario

/**
 * Un tema del diccionario (ej. "Familia", "Abecedario").
 * colorClave es "coral" o "sky": con qué paleta de color se pinta la tarjeta del tema
 * (coral = comunicación personal, sky = entorno y aprendizaje).
 */
data class SubCategoria(
    val id: String,
    val etiqueta: String,
    val esLetras: Boolean = false,
    val palabras: List<String>,
    val colorClave: String
)

/**
 * LISTA FINAL DE PALABRAS del diccionario (la definida por el equipo).
 * Cada tema lleva, en el comentario, su número y nombre tal como aparecen en esa lista.
 * La etiqueta es el nombre corto que se ve en la tarjeta (los nombres largos no caben en el celular).
 *
 * Para agregar o quitar una palabra: se edita la lista de su tema y, si no es letra ni número,
 * se le pone su emoji en EMOJI (si no, se ve 🖐️). Hay pruebas que avisan si algo queda mal
 * (app/src/test/.../DiccionarioTest.kt).
 */
object DiccionarioRepo {

    val TODAS: List<SubCategoria> = listOf(
        // 1. Familia
        SubCategoria("familia", "Familia", palabras = listOf("Mamá", "Papá", "Abuela", "Abuelo", "Hermano", "Hermana", "Tío", "Tía", "Primo", "Prima"), colorClave = "coral"),
        // 2. Emociones
        SubCategoria("emociones", "Emociones", palabras = listOf("Feliz", "Triste", "Enojado", "Asustado", "Cansado"), colorClave = "coral"),
        // 3. Necesidades básicas
        SubCategoria("necesidades", "Necesidades básicas", palabras = listOf("Hambre", "Sed", "Comer", "Beber agua", "Dormir", "Baño", "Frío", "Calor"), colorClave = "coral"),
        // 4. Saludos y cortesía
        SubCategoria("saludos", "Saludos y cortesía", palabras = listOf("Hola", "Adiós", "Buenos días", "Buenas tardes", "Buenas noches", "Gracias", "Por favor", "Sí", "No", "Lo siento"), colorClave = "coral"),
        // 5. Expresiones funcionales
        SubCategoria("expresiones", "Expresiones funcionales", palabras = listOf("No entender", "Repetir", "Despacio", "Explicar", "Ayudar", "Respetar", "Trabajar en grupo", "Participar"), colorClave = "coral"),
        // 7. Contexto escolar – Lugares
        SubCategoria("colegio_lugares", "Lugares del colegio", palabras = listOf("Colegio", "Salón de clase", "Biblioteca", "Patio", "Cafetería"), colorClave = "sky"),
        // 8. Contexto escolar – Objetos
        SubCategoria("colegio_objetos", "Objetos del colegio", palabras = listOf("Cuaderno", "Libro", "Lápiz", "Borrador", "Colores", "Regla", "Tijeras", "Pegante", "Maleta", "Cartuchera"), colorClave = "sky"),
        // 6. Contexto escolar – Personas (Compañero) y 9. (sin título en la lista): juntos en un solo tema
        SubCategoria("colegio_otros", "Más del colegio", palabras = listOf("Compañero", "Clase", "Examen", "Restaurante"), colorClave = "sky"),
        // 10. Acciones en el hogar – Lugares
        SubCategoria("casa_lugares", "Lugares de la casa", palabras = listOf("Casa", "Sala", "Cocina", "Estufa", "Comedor", "Habitación"), colorClave = "sky"),
        // 11. Acciones en el hogar – Objetos (sin «Silla»: se hace igual que «Sentarse» y en Seña a texto se confundían)
        SubCategoria("casa_objetos", "Objetos de la casa", palabras = listOf("Cama", "Mesa", "Puerta", "Ventana", "Televisor", "Nevera", "Plato", "Vaso", "Cuchara", "Cepillar los dientes", "Jabón", "Toalla"), colorClave = "sky"),
        // 12. Acciones en el hogar – Acciones
        SubCategoria("casa_acciones", "Acciones en casa", palabras = listOf("Bañarse", "Vestirse", "Desvestirse", "Jugar", "Guardar juguetes", "Limpiar", "Abrir", "Cerrar", "Sentarse"), colorClave = "sky"),
        // 13. Partes del cuerpo
        SubCategoria("cuerpo", "Partes del cuerpo", palabras = listOf("Cabeza", "Cabello", "Cara", "Ojos", "Oreja", "Nariz", "Boca", "Diente", "Cuello", "Hombros", "Brazo", "Manos", "Dedo", "Espalda", "Pierna"), colorClave = "sky"),
        // 14. Salud funcional social – Personas (Médico, Enfermera) y 15. (sin título en la lista): juntos en un solo tema
        SubCategoria("salud_ayuda", "Salud y seguridad", palabras = listOf("Médico", "Enfermera", "Me duele la cabeza", "Me duele el estómago", "Peligro", "Llamar", "Llamar a mamá", "Llamar al profesor", "Llamar al médico", "Alto", "Cuidar"), colorClave = "sky"),
        // 16. (sin título en la lista; en la lista aparece como "14. Hospital")
        SubCategoria("salud_lugares", "Lugares de la salud", palabras = listOf("Hospital"), colorClave = "sky"),
        // 17. Acciones en el ámbito escolar y casa
        SubCategoria("acciones", "Yo puedo…", palabras = listOf("Correr", "Saltar", "Leer", "Escribir", "Esperar"), colorClave = "sky"),
        // 18. Animales
        SubCategoria("animales", "Animales", palabras = listOf("Perro", "Gato", "Mico", "Caballo", "Pez", "Vaca"), colorClave = "sky"),
        // 19. Colores
        SubCategoria("colores", "Colores", palabras = listOf("Rojo", "Azul", "Verde", "Amarillo", "Naranja", "Negro", "Blanco"), colorClave = "sky"),
        // 20. Números
        SubCategoria("numeros", "Números", esLetras = true, palabras = listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"), colorClave = "sky"),
        // 21. Vocales
        SubCategoria("vocales", "Vocales", esLetras = true, palabras = listOf("A", "E", "I", "O", "U"), colorClave = "sky"),
        // 22. Abecedario
        SubCategoria("abecedario", "Abecedario", esLetras = true, palabras = "ABCDEFGHIJKLMNÑOPQRSTUVWXYZ".map { it.toString() }, colorClave = "sky")
    )

    val EMOJI: Map<String, String> = mapOf(
        "Mamá" to "👩", "Papá" to "👨", "Abuela" to "👵", "Abuelo" to "👴",
        "Hermano" to "🧒", "Hermana" to "👧", "Tío" to "🧑", "Tía" to "👩",
        "Primo" to "🧒", "Prima" to "👧", "Feliz" to "😄", "Triste" to "😢",
        "Enojado" to "😠", "Asustado" to "😨", "Cansado" to "😴",
        "Hambre" to "🍽️", "Sed" to "🥤", "Comer" to "🍴", "Beber agua" to "💧",
        "Dormir" to "🛌", "Baño" to "🚽", "Frío" to "🥶",
        "Calor" to "🥵", "Hola" to "👋", "Adiós" to "👋", "Buenos días" to "🌅",
        "Buenas tardes" to "🌇", "Buenas noches" to "🌙", "Gracias" to "🙏", "Por favor" to "🤲",
        "Sí" to "👍", "No" to "👎", "Lo siento" to "🙁", "No entender" to "❓",
        "Repetir" to "🔁", "Despacio" to "🐢", "Explicar" to "💬",
        "Ayudar" to "🤝", "Respetar" to "💛", "Trabajar en grupo" to "👥", "Participar" to "✋",
        "Compañero" to "🧑‍🤝‍🧑",
        "Colegio" to "🏫", "Salón de clase" to "🧑‍🎓", "Biblioteca" to "📚", "Patio" to "🌳",
        "Cafetería" to "🍽️", "Cuaderno" to "📓", "Libro" to "📖", "Lápiz" to "✏️",
        "Borrador" to "🧽", "Colores" to "🎨", "Regla" to "📏", "Tijeras" to "✂️",
        "Pegante" to "🧴", "Maleta" to "🎒", "Cartuchera" to "🖊️",
        "Clase" to "🏫", "Examen" to "📝", "Restaurante" to "🍽️", "Casa" to "🏠",
        "Sala" to "🛋️", "Cocina" to "🍳", "Comedor" to "🍽️", "Habitación" to "🛏️",
        "Cama" to "🛏️", "Mesa" to "🪑", "Puerta" to "🚪",
        "Ventana" to "🪟", "Televisor" to "📺", "Nevera" to "🧊", "Estufa" to "🔥",
        "Plato" to "🍽️", "Vaso" to "🥛", "Cuchara" to "🥄", "Cepillar los dientes" to "🪥",
        "Jabón" to "🧼", "Toalla" to "🧻", "Bañarse" to "🛁",
        "Vestirse" to "👕", "Desvestirse" to "👕", "Jugar" to "🎲", "Guardar juguetes" to "🧸",
        "Limpiar" to "🧹", "Abrir" to "🔓", "Cerrar" to "🔒", "Sentarse" to "🪑",
        "Cabeza" to "👤", "Cabello" to "💇", "Cara" to "🙂", "Ojos" to "👀",
        "Oreja" to "👂", "Nariz" to "👃", "Boca" to "👄", "Diente" to "🦷",
        "Cuello" to "🧣", "Hombros" to "💪", "Brazo" to "💪", "Manos" to "✋",
        "Dedo" to "🖐️", "Espalda" to "🔙", "Pierna" to "🦵",
        "Médico" to "👨‍⚕️", "Enfermera" to "👩‍⚕️",
        "Me duele la cabeza" to "🤕", "Me duele el estómago" to "🤢", "Peligro" to "⚠️",
        "Llamar" to "📞", "Llamar a mamá" to "📞", "Llamar al profesor" to "📞", "Llamar al médico" to "📞",
        "Alto" to "🛑", "Cuidar" to "⚠️", "Hospital" to "🏥",
        "Correr" to "🏃", "Saltar" to "🤸",
        "Leer" to "📖", "Escribir" to "✍️",
        "Esperar" to "⏳", "Perro" to "🐶", "Gato" to "🐱", "Mico" to "🐒",
        "Caballo" to "🐴", "Pez" to "🐟", "Vaca" to "🐮", "Rojo" to "🔴",
        "Azul" to "🔵", "Verde" to "🟢", "Amarillo" to "🟡", "Naranja" to "🟠",
        "Negro" to "⚫", "Blanco" to "⚪"
    )

    fun icono(palabra: String, esLetras: Boolean): String {
        if (esLetras) return palabra
        return EMOJI[palabra] ?: "🖐️"
    }

    fun subcategoria(id: String): SubCategoria? = TODAS.find { it.id == id }
}
