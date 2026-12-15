package com.deckapp.core.data.backup

import com.deckapp.core.model.backup.FullBackupDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SandboxGeneratorPackTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `sandbox_generator starter pack json is valid and contains full system rules and rollable tables`() {
        val packFile = File("src/main/assets/starter_packs/sandbox_generator.json")
        val altPackFile = File("core/data/src/main/assets/starter_packs/sandbox_generator.json")
        val fileToRead = if (packFile.exists()) packFile else altPackFile

        assertTrue("El archivo sandbox_generator.json debe existir en assets", fileToRead.exists())

        val jsonString = fileToRead.readText().trimStart('\uFEFF')
        val pack = json.decodeFromString<FullBackupDto>(jsonString)

        // 1. Verificación de Reglas del Sistema (13 capítulos completos)
        assertEquals("Debe incluir los 13 capítulos del manual en SystemRules", 13, pack.systemRules.size)
        assertTrue("Todas las reglas deben pertenecer a Sandbox Generator", pack.systemRules.all { it.gameSystem == "Sandbox Generator" })
        
        val cap1 = pack.systemRules.find { it.title.contains("Capítulo 1") || it.title.contains("CAPÍTULO 1") }
        assertNotNull("Debe incluir el Capítulo 1", cap1)

        val cap12 = pack.systemRules.find { it.title.contains("12") && it.title.contains("Facciones") }
        assertNotNull("Debe incluir el Capítulo 12 de Facciones", cap12)

        val cap13 = pack.systemRules.find { it.title.contains("13") && it.title.contains("Hechicería") }
        assertNotNull("Debe incluir el Capítulo 13 de Hechicería", cap13)

        // 2. Verificación de Tablas Aleatorias
        assertTrue("Debe incluir más de 50 tablas aleatorias", pack.randomTables.size >= 50)
        assertTrue("Debe incluir más de 500 entradas de tablas", pack.tableEntries.size >= 500)

        // 3. Verificación de Tablas Clave
        val biomeTable = pack.randomTables.find { it.name.contains("Bioma") }
        assertNotNull("Debe incluir la tabla de Biomas", biomeTable)

        val focalTable = pack.randomTables.find { it.name.contains("Punto Focal") }
        assertNotNull("Debe incluir la tabla de Puntos Focales", focalTable)

        val factionsTable = pack.randomTables.find { it.name.contains("Rango de Nobleza") }
        assertNotNull("Debe incluir la tabla de Rango y Dominio Nobiliario", factionsTable)

        val wizardTowerTable = pack.randomTables.find { it.name.contains("Sustantivo para Nombre de Torre") }
        assertNotNull("Debe incluir la tabla de nombres de torres de magos", wizardTowerTable)

        // 4. Verificación de subtablas conectadas
        val connectedEntries = pack.tableEntries.filter { it.subTableRef != null }
        assertTrue("Debe haber entradas con subtablas referenciadas", connectedEntries.isNotEmpty())
    }
}
