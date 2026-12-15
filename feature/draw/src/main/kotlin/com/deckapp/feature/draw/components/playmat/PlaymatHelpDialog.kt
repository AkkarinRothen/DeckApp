package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deckapp.core.ui.components.HelpTopic

@Composable
internal fun PlaymatHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Guía del playmat") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Acomodar con menos gestos", style = MaterialTheme.typography.titleSmall)
                        Text("Los mazos viven en los bordes y el centro queda para cartas y recursos. Mazos en los bordes permite cambiar cada borde, ordenar por nombre o ajustar el orden con flechas. Las bandejas se desplazan para acceder a más mazos.")
                        Text("Tocá un mazo para robar al centro o arrastrá hacia la mesa para elegir dónde cae la carta. El botón de descarte de cada mazo muestra sus cartas y permite recuperarlas; también podés soltar una carta encima para descartarla.")
                        Text("Seleccioná una pieza o varias y tocá Mover a… para enviarlas al centro, a un área, a la mano o al descarte. Los bloqueos se respetan.")
                        Text("Tocá cartas superpuestas o una pila para elegir cuál leer sin desplegarla. Anterior y Siguiente recorren sus cartas.")
                        Text("Proteger mesa evita arrastres accidentales. Tocá Acomodar para volver a mover las piezas; podés seguir robando y leyendo mientras está protegida.")
                        Text("Atajos → Recuperar permite guardar o restaurar el estado de mesas, mano, descartes y mazos. Se guarda un punto automático antes de preparar un turno o devolver cartas.")
                        Text("Áreas → Reglas y revelado progresivo permite limitar cartas, alinearlas al entrar y recibirlas boca abajo. Prepará etapas con la selección actual; Revelar próxima carta o próxima etapa descubre las ocultas en orden. Deshacer revierte la preparación y el revelado.")
                        Text("Áreas → Generadores combinados permite guardar recetas con pasos de mazos y tablas. Elegí el destino y las etapas de las cartas; Generar ejecuta la receta y conserva el origen. Si se detiene, mantiene los resultados completados. Atajos → Recuperar permite volver al estado anterior.")
                        Text("En tablet, fijá una carta y tocá otra para compararlas. El deslizador ajusta el ancho del lector.")
                    }
                }
                items(HelpTopic.entries.filter { it != HelpTopic.CONSULT }, key = { it.name }) { topic ->
                    Column {
                        Text(topic.title, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(topic.description, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } })
}
