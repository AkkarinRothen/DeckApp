package com.deckapp.core.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class HelpTopic(val title: String, val description: String) {
    CONSULT("Consultar y editar", "Tocá una referencia para leerla. Mantené pulsado o usá el botón de opciones para editarla, marcarla como favorita o eliminarla. Eliminar siempre pide confirmación."),
    SELECTION("Seleccionar varias piezas", "Activá Seleccionar y tocá las piezas que quieras acomodar. Usá las acciones de selección para moverlas, alinearlas o girarlas juntas. Salí de Seleccionar para volver al arrastre normal."),
    AREAS("Áreas para organizar", "Soltá piezas dentro de un área para asociarlas. Activá Mover su contenido para llevarlas con ella. Ordenar aquí acomoda solo sus piezas; el candado protege el área."),
    PILES("Grupos y pilas", "Un grupo permite mover sus piezas juntas. Si contiene solo cartas, Apilar las reúne en una pila y Desplegar vuelve a mostrarlas. Desagrupar conserva las piezas en la mesa."),
    GESTURES("Mover y leer en la mesa", "Arrastrá una pieza con un dedo. Deslizá sobre un espacio vacío para mover la mesa; usá dos dedos para desplazarla y ampliar. Doble toque abre la carta y mantener pulsado muestra sus acciones."),
    ARRANGE("Ordenar con vista previa", "Elegí qué querés acomodar: toda la mesa, mazos, cartas, selección o un área. Revisá la vista previa y tocá Aplicar o Cancelar. Las piezas bloqueadas permanecen en su sitio.")
}

/** Dismissal is stored separately from game data; the complete guide stays available in Más. */
@Composable
fun ContextualHelpCard(topic: HelpTopic, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("contextual_help", 0) }
    var dismissed by remember(topic) { mutableStateOf(preferences.getBoolean(topic.name, false)) }
    if (!dismissed) {
        Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.medium) {
            Column(Modifier.padding(12.dp)) {
                Text(topic.title, style = MaterialTheme.typography.titleSmall)
                Text(topic.description, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    preferences.edit().putBoolean(topic.name, true).apply()
                    dismissed = true
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Entendido") }
            }
        }
    }
}
