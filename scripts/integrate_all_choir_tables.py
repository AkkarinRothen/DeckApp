"""Integrate all missing Choir of Flesh tables from Obsidian Markdown into DeckApp starter pack.
Updates tables -2217 to -2222 with pure Spanish text and adds new tables from -2223 onwards.
"""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PACK_PATH = ROOT / "core/data/src/main/assets/starter_packs/choir_of_flesh.json"
VAULT_PATH = Path(r"g:\Mi unidad\Vaults\Solo Rol\10 - Sistemas de Juego\Choir_of_Flesh\Choir_of_Flesh_es.md")

def load_markdown_sections():
    content = VAULT_PATH.read_text(encoding="utf-8", errors="replace")
    sections = {}
    current_title = None
    current_lines = []
    for line in content.splitlines():
        m = re.match(r'^(#{1,4})\s+(.+)$', line)
        if m:
            if current_title:
                sections[current_title] = current_lines
            current_title = m.group(2).strip()
            current_lines = []
        else:
            if current_title:
                current_lines.append(line)
    if current_title:
        sections[current_title] = current_lines
    return sections

def parse_standard_table(sections, titles):
    all_entries = []
    for t in titles:
        matching_keys = [k for k in sections if t.lower() in k.lower()]
        for k in matching_keys:
            lines = sections[k]
            table_lines = [l for l in lines if l.strip().startswith('|') and not re.match(r'^\s*\|\s*[-:]+[-| :]*$', l)]
            if len(table_lines) < 2: continue
            for row in table_lines[1:]:
                cells = [c.strip() for c in row.split('|')[1:-1]]
                if not cells: continue
                m = re.match(r'^(\d+)(?:[-–](\d+))?$', cells[0])
                if m:
                    min_r = int(m.group(1))
                    max_r = int(m.group(2)) if m.group(2) else min_r
                    desc_parts = [c for c in cells[1:] if c and c not in ("-", "–")]
                    desc = ": ".join(desc_parts) if len(desc_parts) > 1 else (desc_parts[0] if desc_parts else "")
                    desc = re.sub(r'<br\s*/?>', ' ', desc).strip()
                    all_entries.append((min_r, max_r, desc))
    return all_entries

def parse_bullet_table(sections, titles):
    entries = []
    for t in titles:
        matching_keys = [k for k in sections if t.lower() in k.lower()]
        for k in matching_keys:
            for l in sections[k]:
                if not l.strip().startswith('|') or re.match(r'^\s*\|\s*[-:]+[-| :]*$', l):
                    continue
                cells = [c.strip() for c in l.split('|')[1:-1]]
                for c in cells:
                    m = re.match(r'^(\d+)\s*[•·-]\s*(.+)$', c)
                    if m:
                        r = int(m.group(1))
                        txt = m.group(2).strip()
                        entries.append((r, r, txt))
    entries.sort(key=lambda x: x[0])
    return entries

def parse_double_column_table(sections, titles):
    entries = []
    for t in titles:
        matching_keys = [k for k in sections if t.lower() in k.lower()]
        for k in matching_keys:
            for l in sections[k]:
                if not l.strip().startswith('|') or re.match(r'^\s*\|\s*[-:]+[-| :]*$', l):
                    continue
                cells = [c.strip() for c in l.split('|')[1:-1]]
                if len(cells) >= 4:
                    m1 = re.match(r'^(\d+)(?:[-–](\d+))?$', cells[0])
                    m2 = re.match(r'^(\d+)(?:[-–](\d+))?$', cells[2])
                    if m1 and cells[1]:
                        entries.append((int(m1.group(1)), int(m1.group(2)) if m1.group(2) else int(m1.group(1)), cells[1]))
                    if m2 and cells[3]:
                        entries.append((int(m2.group(1)), int(m2.group(2)) if m2.group(2) else int(m2.group(1)), cells[3]))
    entries.sort(key=lambda x: x[0])
    return entries

def parse_relics(sections):
    entries = []
    matching_keys = [k for k in sections if "Generador de Reliquias Santas".lower() in k.lower()]
    for k in matching_keys:
        lines = sections[k]
        table_lines = [l for l in sections[k] if l.strip().startswith('|') and not re.match(r'^\s*\|\s*[-:]+[-| :]*$', l)]
        for row in table_lines[1:]:
            cells = [c.strip() for c in row.split('|')[1:-1]]
            if len(cells) >= 4:
                m = re.match(r'^(\d+)$', cells[0])
                if m:
                    r = int(m.group(1))
                    txt = f"{cells[1]} de {cells[2]} ({cells[3]})"
                    entries.append((r, r, txt))
    return entries

def parse_settlement_names(sections):
    entries = []
    matching_keys = [k for k in sections if "Generador de Nombres de Asentamiento".lower() in k.lower()]
    for k in matching_keys:
        for row in sections[k]:
            if not row.strip().startswith('|') or re.match(r'^\s*\|\s*[-:]+[-| :]*$', row):
                continue
            cells = [c.strip() for c in row.split('|')[1:-1]]
            if len(cells) >= 3:
                m = re.match(r'^(\d+)$', cells[0])
                if m:
                    r = int(m.group(1))
                    txt = f"Prefijo: «{cells[1]}» | Sufijo: «{cells[2]}»"
                    entries.append((r, r, txt))
    return entries

def parse_split_names(sections):
    male_entries = []
    female_entries = []
    matching_keys = [k for k in sections if "Nombres Aleatorios".lower() in k.lower()]
    for k in matching_keys:
        for row in sections[k]:
            if not row.strip().startswith('|') or re.match(r'^\s*\|\s*[-:]+[-| :]*$', row):
                continue
            cells = [c.strip() for c in row.split('|')[1:-1]]
            if len(cells) >= 3:
                m = re.match(r'^(\d+)(?:[-–](\d+))?$', cells[0])
                if m:
                    min_r = int(m.group(1))
                    max_r = int(m.group(2)) if m.group(2) else min_r
                    if cells[1]:
                        male_entries.append((min_r, max_r, cells[1]))
                    if cells[2]:
                        female_entries.append((min_r, max_r, cells[2]))
    return male_entries, female_entries

def main():
    print(f"Loading starter pack from {PACK_PATH}...")
    with open(PACK_PATH, encoding="utf-8") as f:
        pack = json.load(f)

    sections = load_markdown_sections()
    print(f"Loaded {len(sections)} sections from Obsidian vault.")

    # 1. Update text for existing tables -2217 to -2222 to Spanish
    spanish_existing_updates = {
        -2217: parse_standard_table(sections, ["Tabla de Saqueo (01-46)", "Tabla de Saqueo (47-100)"]),
        -2218: parse_standard_table(sections, ["Tabla de Búsqueda de Suministros (Scavenging)"]),
        -2219: parse_standard_table(sections, ["Eventos de Asentamiento (01-45)", "Eventos de Asentamiento (46-100)"]),
        -2220: parse_standard_table(sections, ["El Toque de lo Sobrenatural: El Precio del Coro"]),
        -2221: parse_standard_table(sections, ["Dones de los Deshechos (1-10)", "Dones de los Deshechos (11-20)"]),
        -2222: parse_standard_table(sections, ["Complicaciones del Oráculo"])
    }

    # Filter out old entries for -2217 to -2222
    pack["tableEntries"] = [e for e in pack.get("tableEntries", []) if e.get("tableId") not in spanish_existing_updates]

    entry_id_counter = -6000

    # Add translated Spanish entries for -2217 to -2222
    for tid, entries in spanish_existing_updates.items():
        for min_r, max_r, desc in entries:
            pack["tableEntries"].append({
                "id": entry_id_counter,
                "tableId": tid,
                "minRoll": min_r,
                "maxRoll": max_r,
                "weight": 1,
                "text": desc,
                "sortOrder": min_r
            })
            entry_id_counter -= 1

    print("Updated tables -2217 to -2222 with pure Spanish entries.")

    # 2. Definitions for all new tables
    male_names, female_names = parse_split_names(sections)

    new_table_definitions = [
        # Campaña y Misiones
        {
            "id": -2223,
            "name": "Ganchos de Empresa",
            "category": "Campaña",
            "description": "Motivos, ruegos y semillas de misterio que impulsan una expedición o misión.",
            "rollFormula": "1d20",
            "entries": parse_standard_table(sections, ["Ganchos de Empresa (1-10)", "Ganchos de Empresa (11-20)"])
        },
        {
            "id": -2224,
            "name": "Desarrollos de Empresa",
            "category": "Campaña",
            "description": "Giros de trama, revelaciones y pistas inesperadas durante la misión.",
            "rollFormula": "1d20",
            "entries": parse_standard_table(sections, ["Desarrollos de Empresa (1-10)", "Desarrollos de Empresa (11-20)"])
        },
        {
            "id": -2225,
            "name": "Eventos de Tensión de Empresa",
            "category": "Campaña",
            "description": "Peligros súbitos, trampas vivientes o emboscadas que elevan la tensión.",
            "rollFormula": "1d20",
            "entries": parse_standard_table(sections, ["Eventos de Tensión de Empresa (1-10)", "Eventos de Tensión de Empresa (11-20)"])
        },
        {
            "id": -2226,
            "name": "Clímax de Empresa",
            "category": "Campaña",
            "description": "Resoluciones dramáticas, victorias amargas o desenlaces del conflicto.",
            "rollFormula": "1d20",
            "entries": parse_standard_table(sections, ["Clímax de Empresa (1-10)", "Clímax de Empresa (11-20)"])
        },

        # Combate Táctico e IA Enemiga
        {
            "id": -2227,
            "name": "IA Enemiga: Selección de Objetivo",
            "category": "Combate Táctico",
            "description": "Determina a qué objetivo atacará el monstruo o sirviente del Coro.",
            "rollFormula": "1d6",
            "entries": parse_standard_table(sections, ["Procedimientos de Incursión: Objetivo Enemigo"])
        },
        {
            "id": -2228,
            "name": "IA Enemiga: Sin Heridas Mayores",
            "category": "Combate Táctico",
            "description": "Comportamiento agresivo estándar del enemigo cuando está ileso.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["Acciones Enemigas: Sin Heridas Mayores"])
        },
        {
            "id": -2229,
            "name": "IA Enemiga: Con 1 Herida Mayor",
            "category": "Combate Táctico",
            "description": "Comportamiento táctico o de apoyo cuando el enemigo ha sido herido.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["Acciones Enemigas: Una Herida Mayor"])
        },
        {
            "id": -2230,
            "name": "IA Enemiga: Con 2+ Heridas Mayores",
            "category": "Combate Táctico",
            "description": "Comportamiento desesperado, furia asesina o intento de huida.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["Acciones Enemigas: Dos o más Heridas Mayores"])
        },
        {
            "id": -2231,
            "name": "Terreno de Combate: Número de Elementos",
            "category": "Combate Táctico",
            "description": "Cantidad de características y obstáculos presentes en la arena de batalla.",
            "rollFormula": "1d12",
            "entries": parse_standard_table(sections, ["Terreno en Combate: Número de Características"])
        },
        {
            "id": -2232,
            "name": "Características de Terreno de Combate",
            "category": "Combate Táctico",
            "description": "Peligros y coberturas interactivas en la cuadrícula de batalla.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["Características del Terreno"])
        },
        {
            "id": -2233,
            "name": "Dificultad del Encuentro",
            "category": "Combate Táctico",
            "description": "Determina el nivel de amenaza y dificultad global del encuentro.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["Dificultad del Encuentro"])
        },
        {
            "id": -2234,
            "name": "Terreno Peligroso en Incursión",
            "category": "Exploración",
            "description": "Peligros ambientales y derrumbes al avanzar por los nodos de incursión.",
            "rollFormula": "1d6",
            "entries": parse_standard_table(sections, ["Terreno Peligroso"])
        },

        # Exploración y Habitaciones
        {
            "id": -2235,
            "name": "Lugares en Ruinas y Hallazgos",
            "category": "Exploración",
            "description": "100 Puntos de Interés (PdI) y habitaciones desoladas para incursiones.",
            "rollFormula": "1d100",
            "entries": parse_bullet_table(sections, ["Lugares en Ruinas y Hallazgos"])
        },
        {
            "id": -2236,
            "name": "Supervivientes del Páramo",
            "category": "Supervivientes",
            "description": "Supervivientes y errantes que pueden ser rescatados o reclutados para el refugio.",
            "rollFormula": "1d100",
            "entries": parse_standard_table(sections, [
                "Tabla de Supervivientes (01-25)", "Tabla de Supervivientes (26-50)",
                "Tabla de Supervivientes (51-75)", "Tabla de Supervivientes (76-100)"
            ])
        },

        # Oráculos
        {
            "id": -2237,
            "name": "Oráculo: ¿Hay Algo de Interés?",
            "category": "Oráculo",
            "description": "Determina si una búsqueda meticulosa en la zona descubre algo notable.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["¿Hay Algo de Interés?"])
        },
        {
            "id": -2238,
            "name": "Oráculo: Significancia del Hallazgo",
            "category": "Oráculo",
            "description": "Determina la naturaleza positiva, peligrosa o temática de un descubrimiento.",
            "rollFormula": "1d8",
            "entries": parse_standard_table(sections, ["Significancia del Hallazgo"])
        },
        {
            "id": -2239,
            "name": "Oráculo: Tabla de Acción",
            "category": "Oráculo",
            "description": "100 verbos y acciones dramáticas para responder preguntas abiertas.",
            "rollFormula": "1d100",
            "entries": parse_bullet_table(sections, ["Tablas de Acción y Tema: Acción"])
        },
        {
            "id": -2240,
            "name": "Oráculo: Tabla de Tema",
            "category": "Oráculo",
            "description": "100 sustantivos y conceptos temáticos para interpretar con el oráculo.",
            "rollFormula": "1d100",
            "entries": parse_bullet_table(sections, ["Tablas de Acción y Tema: Tema"])
        },

        # PNJs y Roleplay
        {
            "id": -2241,
            "name": "Reacción Inicial de PNJs",
            "category": "PNJs",
            "description": "Disposición primera del personaje no jugador al encontrarse.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["Reacción Inicial de PNJs"])
        },
        {
            "id": -2242,
            "name": "Detalle de Reacción de PNJs",
            "category": "PNJs",
            "description": "Matiz específico de interacción del PNJ (despectivo, curioso, agradecido...).",
            "rollFormula": "1d12",
            "entries": parse_standard_table(sections, ["Detalle de la Reacción del Personaje"])
        },
        {
            "id": -2243,
            "name": "Estado Emocional de PNJs",
            "category": "PNJs",
            "description": "Sentimiento predominante en el PNJ (alegre, paranoico, quebrado...).",
            "rollFormula": "1d12",
            "entries": parse_standard_table(sections, ["Estado Emocional del Personaje"])
        },
        {
            "id": -2244,
            "name": "Generador de PNJs: Naturaleza",
            "category": "PNJs",
            "description": "Personalidad y temple innato del superviviente.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["Generador de PNJs: Naturaleza"])
        },
        {
            "id": -2245,
            "name": "Generador de PNJs: Actividad",
            "category": "PNJs",
            "description": "¿Qué está haciendo el superviviente cuando lo descubres?",
            "rollFormula": "1d20",
            "entries": parse_standard_table(sections, ["Generador de PNJs: Actividad"])
        },

        # Creación y Mutaciones
        {
            "id": -2246,
            "name": "Estigmas del Abismo",
            "category": "Mutaciones",
            "description": "Malformaciones y aflicciones negativas impuestas por la Carne.",
            "rollFormula": "1d20",
            "entries": parse_standard_table(sections, ["Estigmas del Abismo (1-10)", "Estigmas del Abismo (11-20)"])
        },
        {
            "id": -2247,
            "name": "Desventajas de Personaje",
            "category": "Creación",
            "description": "Taras, defectos y vulnerabilidades del superviviente.",
            "rollFormula": "1d12",
            "entries": parse_standard_table(sections, ["Desventajas (Drawbacks)"])
        },
        {
            "id": -2248,
            "name": "Vínculos y Relaciones",
            "category": "Creación",
            "description": "Lazos de sangre, lealtad o sospecha entre miembros del grupo.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["Vínculos y Relaciones"])
        },
        {
            "id": -2249,
            "name": "Generador de Nombres de Asentamiento",
            "category": "Asentamiento",
            "description": "Generador de nombres épicos y evocadores para el refugio.",
            "rollFormula": "1d20",
            "entries": parse_settlement_names(sections)
        },

        # Botín y Equipamiento
        {
            "id": -2250,
            "name": "Armas Aleatorias",
            "category": "Equipo",
            "description": "Hallazgo específico de armas medievales y reliquias marciales.",
            "rollFormula": "1d100",
            "entries": parse_standard_table(sections, ["Armas Aleatorias"])
        },
        {
            "id": -2251,
            "name": "Armaduras y Escudos Aleatorios",
            "category": "Equipo",
            "description": "Protecciones, cotas de malla, cascos y escudos rescatados.",
            "rollFormula": "1d100",
            "entries": parse_standard_table(sections, ["Armaduras y Escudos Aleatorios"])
        },
        {
            "id": -2252,
            "name": "Equipo Misceláneo Aleatorio",
            "category": "Equipo",
            "description": "Mochilas, linternas, cuerdas, suministros médicos y herramientas.",
            "rollFormula": "1d100",
            "entries": parse_double_column_table(sections, ["Equipo Aleatorio"])
        },
        {
            "id": -2253,
            "name": "Artefactos de Poder",
            "category": "Equipo",
            "description": "Obras maestras, armaduras bendecidas y reliquias singulares.",
            "rollFormula": "1d4",
            "entries": parse_standard_table(sections, ["Artefactos"])
        },
        {
            "id": -2254,
            "name": "Generador de Reliquias Santas",
            "category": "Equipo",
            "description": "Reliquias sagradas tridimensionales de los mártires de la vieja fe.",
            "rollFormula": "1d20",
            "entries": parse_relics(sections)
        },
        {
            "id": -2255,
            "name": "Objetos Apocalípticos",
            "category": "Equipo",
            "description": "Componentes monstruosos de abominaciones y talismanes oscuros.",
            "rollFormula": "1d20",
            "entries": parse_double_column_table(sections, ["Objetos Apocalípticos"])
        },
        {
            "id": -2256,
            "name": "Comercio de Recursos y Precios",
            "category": "Asentamiento",
            "description": "Precios de trueque y demanda de suministros en el refugio.",
            "rollFormula": "1d8",
            "entries": parse_standard_table(sections, ["Comercio de Recursos y Precios"])
        },
        {
            "id": -2257,
            "name": "Nombres Aleatorios Masculinos",
            "category": "PNJs",
            "description": "Nombres medievales arcaicos masculinos para supervivientes.",
            "rollFormula": "1d100",
            "entries": male_names
        },
        {
            "id": -2258,
            "name": "Nombres Aleatorios Femeninos",
            "category": "PNJs",
            "description": "Nombres medievales arcaicos femeninos para supervivientes.",
            "rollFormula": "1d100",
            "entries": female_names
        },
        {
            "id": -2259,
            "name": "Ciudadanos Notables del Refugio",
            "category": "Asentamiento",
            "description": "Habitantes destacados y artesanos del refugio inicial.",
            "rollFormula": "1d10",
            "entries": parse_standard_table(sections, ["Ciudadanos Notables"])
        },
        {
            "id": -2260,
            "name": "Consecuencias del Viaje por Mácula",
            "category": "Exploración",
            "description": "Efectos y daños sufridos según la Mácula Total acumulada en la travesía.",
            "rollFormula": "1d4",
            "entries": parse_standard_table(sections, ["Mácula Total y Consecuencias del Viaje"])
        }
    ]

    existing_table_ids = {t["id"] for t in pack.get("randomTables", [])}

    added_tables_count = 0
    added_entries_count = 0

    for tdef in new_table_definitions:
        tid = tdef["id"]
        entries = tdef.get("entries", [])
        
        # Add table header
        table_obj = {
            "id": tid,
            "name": tdef["name"],
            "category": tdef["category"],
            "description": tdef["description"],
            "rollFormula": tdef["rollFormula"],
            "rollMode": "RANGE",
            "isPinned": True,
            "sourceType": "STARTER_PACK",
            "sourceName": "Choir of Flesh",
            "isBuiltIn": True,
            "sortOrder": abs(tid),
            "createdAt": 1776300000000,
            "sourcePack": "Choir of Flesh"
        }
        
        if tid in existing_table_ids:
            # Update existing table metadata
            for i, existing in enumerate(pack["randomTables"]):
                if existing["id"] == tid:
                    pack["randomTables"][i] = table_obj
                    break
        else:
            pack["randomTables"].append(table_obj)
            existing_table_ids.add(tid)
            added_tables_count += 1

        # Add entries
        for min_r, max_r, desc in entries:
            pack["tableEntries"].append({
                "id": entry_id_counter,
                "tableId": tid,
                "minRoll": min_r,
                "maxRoll": max_r,
                "weight": 1,
                "text": desc,
                "sortOrder": min_r
            })
            entry_id_counter -= 1
            added_entries_count += 1

    # Also update Tactical Map pins for Incursion Grid (-3001) to link to Incursion PoI table (-2235)!
    if "tacticalMapPins" in pack:
        for pin in pack["tacticalMapPins"]:
            if pin.get("mapId") == -3001 and pin.get("tableLinksJson"):
                links = json.loads(pin["tableLinksJson"])
                # Add Lugares en Ruinas / PdI if not present
                if not any(l.get("tableId") == -2235 for l in links):
                    links.append({"tableId": -2235, "label": "Lugar/PdI"})
                pin["tableLinksJson"] = json.dumps(links, ensure_ascii=False)

    print(f"Total tables now: {len(pack['randomTables'])} (Added: {added_tables_count})")
    print(f"Total entries now: {len(pack['tableEntries'])} (New entries added: {added_entries_count})")

    PACK_PATH.write_text(json.dumps(pack, ensure_ascii=False, indent=4) + "\n", encoding="utf-8")
    print(f"Successfully saved {PACK_PATH}!")

if __name__ == "__main__":
    main()
