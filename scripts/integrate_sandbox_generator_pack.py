"""Script to extract, parse, validate and compile Sandbox Generator + all expansions
into DeckApp's starter pack JSON (core/data/src/main/assets/starter_packs/sandbox_generator.json).
"""
import json
import os
import re
import sys
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parents[1]
VAULT_DIR = Path(r"G:\Mi unidad\Vaults\Solo Rol\10 - Sistemas de Juego\1.Sandbox Generator")
OUTPUT_PACK = ROOT / "core/data/src/main/assets/starter_packs/sandbox_generator.json"

PACK_NAME = "sandbox_generator.json"
GAME_SYSTEM = "Sandbox Generator"
SOURCE_NAME = "Sandbox Generator"

# Starting ID offset for Sandbox Generator
TABLE_ID_START = -3001
RULE_ID_START = -3901
REF_TABLE_ID_START = -3801

def clean_markdown_for_app(text: str) -> str:
    """Cleans Obsidian-specific wikilinks and tags so that it renders beautifully in Compose Markdown."""
    # Convert [[Link|Alias]] -> **Alias**
    text = re.sub(r'\[\[(?:[^|\]]+\|)?([^\]]+)\]\]', r'**\1**', text)
    # Remove block identifiers like ^bioma-inicial
    text = re.sub(r'\^[a-zA-Z0-9_-]+', '', text)
    # Remove dice roller expressions like `dice: [[...]]|text(...)`
    text = re.sub(r'`dice:[^`]+`', '', text)
    # Clean excessive trailing blank lines
    text = re.sub(r'\n{3,}', '\n\n', text)
    return text.strip()

def parse_formula(header_or_title: str) -> str:
    """Extracts roll formula from header, or defaults to 1d6 / 1d10 / 1d20 / 2d6."""
    m = re.search(r'\b(2d6|1d2|1d3|1d4|1d6|1d8|1d10|1d12|1d20|1d24|1d30|1d100|d4|d6|d8|d10|d12|d20|d24|d30|d100)\b', header_or_title, re.I)
    if m:
        f = m.group(1).lower()
        if not f.startswith(('1d', '2d')):
            f = '1' + f
        return f
    return "1d6"

def parse_roll_range(cell: str) -> tuple[int, int]:
    """Parses roll ranges like '1', '1–4', '1-2', '5-6', '10'."""
    cell = cell.replace('–', '-').replace('—', '-').strip()
    m = re.match(r'^(\d+)(?:\s*-\s*(\d+))?$', cell)
    if m:
        min_r = int(m.group(1))
        max_r = int(m.group(2)) if m.group(2) else min_r
        return min_r, max_r
    # If cell is like '1d2+1' or other text
    digits = re.findall(r'\d+', cell)
    if digits:
        v = int(digits[0])
        return v, v
    return 1, 1

def build_system_rules() -> list[dict]:
    """Extracts all 13 chapters as SystemRuleBackupDto."""
    rules = []
    cap_files = sorted([f for f in VAULT_DIR.iterdir() if f.name.startswith("Cap ") and f.suffix == ".md"],
                       key=lambda f: int(re.search(r'\d+', f.name).group(0)))
    
    chapter_categories = {
        1: "Biomas y Mapa",
        2: "Landmarks",
        3: "Asentamientos",
        4: "Mazmorras",
        5: "Generadores",
        6: "Marítimo",
        7: "Biomas y Climas",
        8: "Landmarks Naturales",
        9: "Landmarks Artificiales",
        10: "Landmarks Mágicos",
        11: "Expansión Urbana",
        12: "Facciones y Dominios",
        13: "Hechicería y Torres"
    }
    
    for i, f in enumerate(cap_files, start=1):
        raw_text = f.read_text(encoding="utf-8", errors="replace")
        clean_text = clean_markdown_for_app(raw_text)
        
        # Extract title from first H1
        first_line = raw_text.splitlines()[0] if raw_text.splitlines() else f.stem
        title_m = re.match(r'^#\s+(.+)$', first_line)
        title = title_m.group(1).strip() if title_m else f.stem
        # Clean icons from start of title if duplicated
        title = re.sub(r'^[^\w\s]+\s*', '', title).strip()
        if not title.lower().startswith("cap"):
            title = f"Capítulo {i}: {title}"
            
        rule = {
            "id": RULE_ID_START - (i - 1),
            "title": title,
            "category": chapter_categories.get(i, "Manual"),
            "contentMarkdown": clean_text,
            "gameSystem": GAME_SYSTEM,
            "isPinned": (i in (1, 2, 3, 11, 12)),
            "sortOrder": i,
            "createdAt": 1776500000000 + i * 1000,
            "sourcePack": PACK_NAME
        }
        rules.append(rule)
        print(f"Loaded SystemRule: {title} ({len(clean_text):,} chars)")
    return rules

def build_tables_and_entries() -> tuple[list[dict], list[dict]]:
    """Extracts tables from both Generadores and individual chapters."""
    random_tables = []
    table_entries = []
    
    table_counter = 0
    entry_counter = 0
    
    # Track table names to IDs for resolving subTableRef -> subTableId
    table_name_to_id = {}

    def add_table(name: str, category: str, desc: str, formula: str, rows: list[tuple[int, int, str, str | None]], manual_ref: str = ""):
        nonlocal table_counter, entry_counter
        table_id = TABLE_ID_START - table_counter
        table_counter += 1
        
        full_desc = desc
        if manual_ref:
            full_desc = f"{desc} · 📖 Manual: {manual_ref}" if desc else f"📖 Manual: {manual_ref}"
            
        t_obj = {
            "id": table_id,
            "name": name,
            "category": category,
            "description": full_desc.strip(),
            "rollFormula": formula,
            "rollMode": "RANGE",
            "isNoRepeat": False,
            "isPinned": (category in ("Biomas y Mapa", "Asentamientos y Urbano", "Landmarks")),
            "sourceType": "STARTER_PACK",
            "sourceName": SOURCE_NAME,
            "isBuiltIn": True,
            "sortOrder": 3000 + table_counter,
            "createdAt": 1776500000000 + table_counter * 1000,
            "sourcePack": PACK_NAME
        }
        random_tables.append(t_obj)
        table_name_to_id[name.lower()] = table_id
        
        for idx, (min_r, max_r, text, subref) in enumerate(rows):
            entry_counter += 1
            e_id = (table_id * 100) - idx - 1
            e_obj = {
                "id": e_id,
                "tableId": table_id,
                "minRoll": min_r,
                "maxRoll": max_r,
                "weight": max_r - min_r + 1,
                "text": text.strip(),
                "subTableRef": subref,
                "subTableId": None,
                "sortOrder": idx
            }
            table_entries.append(e_obj)

    # 1. PARSE GENERADORES - TABLAS SANDBOX GENERATOR.MD
    gen_file = VAULT_DIR / "Generadores - Tablas Sandbox Generator.md"
    gen_content = gen_file.read_text(encoding="utf-8", errors="replace")
    
    current_cat = "General"
    sections = re.split(r'\n(?=#{2,3}\s+)', gen_content)
    
    for sec in sections:
        sec = sec.strip()
        if not sec: continue
        first_line = sec.splitlines()[0]
        
        if first_line.startswith("## "):
            cat_title = first_line.removeprefix("## ").strip()
            cat_title = re.sub(r'^[^\w\s]+\s*', '', cat_title).strip()
            cat_title = re.sub(r'^\d+\.\s*', '', cat_title).strip()
            if "Biomas" in cat_title: current_cat = "Biomas y Mapa"
            elif "Urbano" in cat_title or "Mapeo" in cat_title: current_cat = "Asentamientos y Urbano"
            elif "Landmarks" in cat_title: current_cat = "Landmarks"
            elif "Facciones" in cat_title or "Dominios" in cat_title: current_cat = "Facciones y Reinos"
            elif "Hechicería" in cat_title or "Magos" in cat_title: current_cat = "Hechicería y Magia"
            continue
            
        if first_line.startswith("### "):
            raw_title = first_line.removeprefix("### ").strip()
            clean_title = re.sub(r'^[^\w\s]+\s*', '', raw_title).strip()
            formula = parse_formula(clean_title)
            
            tbl_lines = [l for l in sec.splitlines() if l.strip().startswith('|') and not re.match(r'^\s*\|\s*[-:]+[-| :]*$', l)]
            if len(tbl_lines) < 2:
                continue
                
            headers = [c.strip() for c in tbl_lines[0].split('|')[1:-1]]
            rows = []
            
            for row_line in tbl_lines[1:]:
                cells = [c.strip() for c in row_line.split('|')[1:-1]]
                if not cells: continue
                min_r, max_r = parse_roll_range(cells[0])
                
                desc_parts = [clean_markdown_for_app(c) for c in cells[1:] if c and c not in ("-", "–")]
                entry_text = " — ".join(desc_parts) if len(desc_parts) > 1 else (desc_parts[0] if desc_parts else "")
                
                sub_ref = None
                if "Landmark Natural" in entry_text: sub_ref = "Subcategoría de Landmark Natural"
                elif "Landmark Artificial" in entry_text: sub_ref = "Subcategoría de Landmark Artificial"
                elif "Landmark Mágico" in entry_text or "Tecnológico" in entry_text: sub_ref = "Subcategoría de Landmark Mágico"
                elif "Torre de Mago" in entry_text: sub_ref = "Sustantivo para Nombre de Torre"
                elif "Castillo" in entry_text: sub_ref = "Rango de Nobleza y Tamaño del Dominio"
                
                rows.append((min_r, max_r, entry_text, sub_ref))
                
            if rows:
                manual_chapter = "Capítulo 1"
                if current_cat == "Asentamientos y Urbano": manual_chapter = "Capítulo 11 (Expansión Urbana)"
                elif current_cat == "Landmarks": manual_chapter = "Capítulo 8, 9 y 10 (Landmarks Expandidos)"
                elif current_cat == "Facciones y Reinos": manual_chapter = "Capítulo 12 (Facciones y Dominios)"
                elif current_cat == "Hechicería y Magia": manual_chapter = "Capítulo 13 (Hechicería y Torres de Magos)"
                
                add_table(clean_title, current_cat, f"Tabla oficial de {clean_title}.", formula, rows, manual_chapter)

    # 2. CHAPTER 1: BIOMES & HEX MAP
    add_table(
        name="Bioma de Hexágonos Siguientes (Capas en Espiral)",
        category="Biomas y Mapa",
        desc="Determina el terreno al expandir el mapa de hexágonos desde un hexágono inicial.",
        formula="1d10",
        rows=[
            (1, 5, "Mismo bioma que el hexágono previo (crea continuidad de terreno)", None),
            (6, 6, "🌾 Pradera", None),
            (7, 7, "🌲 Bosque", None),
            (8, 8, "⛰️ Colinas", None),
            (9, 9, "🐸 Pantano", None),
            (10, 10, "🏔️ Montañas", None)
        ],
        manual_ref="Capítulo 1, pág. 8"
    )

    add_table(
        name="Características y Puntos de Interés por Hexágono",
        category="Biomas y Mapa",
        desc="Determina el rasgo destacado presente en cada nuevo hexágono explorado.",
        formula="1d6",
        rows=[
            (1, 3, "🗿 Landmark (Punto de Interés Natural, Artificial o Mágico)", "Categoría Principal de Landmark"),
            (4, 4, "🏰 Asentamiento (Aldea, Pueblo, Ciudad, Castillo, Torre o Abadía)", "Tipo de Asentamiento Urbano y Puntos Focales"),
            (5, 5, "🐉 Guarida (Nido o refugio de criatura salvaje o inteligente)", "Naturaleza de la Guarida"),
            (6, 6, "🗝️ Mazmorra (Complejo subterráneo, ruina o tumba)", "Corte Transversal y Arquitectura de Mazmorra")
        ],
        manual_ref="Capítulo 1, pág. 11"
    )

    biome_encounters = {
        "Encuentros en Pradera (Grassland)": [
            (2, 2, "Dinosaurios gigantes del pastizal"), (3, 3, "Ogros errantes"), (4, 4, "Gnolls cazadores"),
            (5, 5, "Orcos en patrulla"), (6, 6, "Goblins incursores"), (7, 7, "Ratas Gigantes"),
            (8, 8, "Manada de Lobos"), (9, 9, "Bandidos en emboscada"), (10, 10, "Berserkers salvajes"),
            (11, 11, "Worgs acechantes"), (12, 12, "Hombre Lobo")
        ],
        "Encuentros en Bosque (Forest)": [
            (2, 2, "Ents guardianes milenarios"), (3, 3, "Arañas Gigantes en las copas"), (4, 4, "Ogros leñadores"),
            (5, 5, "Osos pardos colosales"), (6, 6, "Goblins emboscadores"), (7, 7, "Manada de Lobos grises"),
            (8, 8, "Kobolds tramperos"), (9, 9, "Bandidos proscritos"), (10, 10, "Exploradores Elfos"),
            (11, 11, "Dríadas místicas"), (12, 12, "Hombre Lobo alfa")
        ],
        "Encuentros en Colinas (Hills)": [
            (2, 2, "Mantícoras aladas"), (3, 3, "Basiliscos petrificadores"), (4, 4, "Ogros montañeses"),
            (5, 5, "Orcos de las colinas"), (6, 6, "Goblins de las madrigueras"), (7, 7, "Ratas Gigantes de madriguera"),
            (8, 8, "Lobos esteparios"), (9, 9, "Bandidos de caminos"), (10, 10, "Hombres-Bestia"),
            (11, 11, "Gigantes de las colinas"), (12, 12, "Huiverno (Wyvern) rapaz")
        ],
        "Encuentros en Pantano (Marsh)": [
            (2, 2, "Hombres-Polilla del cenagal"), (3, 3, "Hombres-Hongo esporulantes"), (4, 4, "Hombres-Rana lanceros"),
            (5, 5, "Trolls del cieno regenerativos"), (6, 6, "Esqueletos sumergidos"), (7, 7, "Cocodrilos gigantes"),
            (8, 8, "Zombis putrefactos"), (9, 9, "Orcos de los pantanos"), (10, 10, "Hombres-Lagarto ribereños"),
            (11, 11, "Hombres-Serpiente venenosos"), (12, 12, "Hidra de múltiples cabezas")
        ],
        "Encuentros en Montañas (Mountains)": [
            (2, 2, "Gigantes de Piedra de las cumbres"), (3, 3, "Grifos cazadores"), (4, 4, "Enanos guardianes de pasos"),
            (5, 5, "Kobolds de las minas"), (6, 6, "Orcos de los riscos"), (7, 7, "Osos cavernarios"),
            (8, 8, "Lobos de nieve"), (9, 9, "Bandidos salteadores de cumbres"), (10, 10, "Berserkers nórdicos"),
            (11, 11, "Smilodontes dientes de sable"), (12, 12, "Vampiros en su torreón")
        ]
    }
    for b_title, b_rows in biome_encounters.items():
        parsed_rows = [(r[0], r[1], r[2], None) for r in b_rows]
        add_table(b_title, "Encuentros", "Encuentros aleatorios con criaturas autóctonas del bioma.", "2d6", parsed_rows, "Capítulo 1, pág. 10")

    add_table(
        name="Encuentros Aleatorios Salvajes (Overworld)",
        category="Encuentros",
        desc="Tirada general al viajar por cualquier hexágono no pacificado.",
        formula="2d6",
        rows=[
            (2, 2, "🐉 Dragón (Su guarida está en las cercanías)", "Generador de Dragones: Color y Tipo"),
            (3, 3, "⚔️ Patrulla de Otra Facción Vecina", "Relación entre Facciones Vecinas"),
            (4, 6, "🛡️ Tropas o Habitantes de la Facción Local", None),
            (7, 7, "👥 PNJ Independientes (Viajeros, mercaderes, peregrinos)", "Generador de PNJ: Profesión y Ocupación"),
            (8, 11, "🐾 Monstruo Nativo del Bioma (Tirar en tabla de encuentros del bioma)", None),
            (12, 12, "🔮 Mago o Hechicero (Torre o ermitaño cercano)", "Sustantivo para Nombre de Torre")
        ],
        manual_ref="Capítulo 1, pág. 14"
    )

    add_table(
        name="Eventos de Reino y Facciones de SG Base",
        category="Facciones y Reinos",
        desc="Determina sucesos políticos o crisis inmediatas en una facción.",
        formula="1d12",
        rows=[
            (1, 1, "Asesinato de un líder o comandante regio", None),
            (2, 2, "Celebración, gran torneo o festival público", None),
            (3, 3, "Maldición oscura cayendo sobre las tierras de la facción", None),
            (4, 4, "Misión Sagrada, cruzada o voto religioso formal", None),
            (5, 5, "Situación de rehenes o secuestro político", None),
            (6, 6, "Aliado misterioso ofreciendo pactos arcanos", None),
            (7, 7, "Negociaciones diplomáticas tensas con otra facción", None),
            (8, 8, "Construcción o traslado a una nueva sede o fortaleza", None),
            (9, 9, "Nuevo líder accediendo al poder mediante intrigas o sucesión", None),
            (10, 10, "Plaga, hambruna o enfermedad diezmando las aldeas", None),
            (11, 11, "Tratado de paz o comercio firmado solemnemente", None),
            (12, 12, "¡Guerra declarada abiertamente!", None)
        ],
        manual_ref="Capítulo 1, pág. 12"
    )

    # 3. CHAPTER 2: LANDMARKS
    add_table(
        name="Subcategoría de Landmark Natural",
        category="Landmarks",
        desc="Determina el tipo específico de punto de interés natural.",
        formula="1d6",
        rows=[
            (1, 1, "Flora y Vegetación Prominente (A)", "Landmarks Naturales: Flora y Vegetación A"),
            (2, 2, "Flora y Micología Rara (B)", "Landmarks Naturales: Flora y Vegetación B"),
            (3, 3, "Agua e Hidrología", "Landmarks Naturales: Agua e Hidrología"),
            (4, 4, "Geología y Minerales (A)", "Landmarks Naturales: Geología y Minerales A"),
            (5, 5, "Geología y Formaciones Rocosas (B)", "Landmarks Naturales: Geología y Formaciones B"),
            (6, 6, "Fauna y Animales Colosales", "Landmarks Naturales: Fauna y Estructuras Animales")
        ],
        manual_ref="Capítulo 2, pág. 18"
    )

    add_table(
        name="Landmarks Naturales: Flora y Vegetación A",
        category="Landmarks",
        desc="Árboles colosales, flores gigantes y anomalías vegetales.",
        formula="1d10",
        rows=[
            (1, 1, "Zona quemada por fuego arcano o rayo", None),
            (2, 2, "Área invadida por zarzas espinosas impenetrables", None),
            (3, 3, "Árbol centenario gigante visible a leguas", None),
            (4, 4, "Árbol muerto colosal como esqueleto de madera", None),
            (5, 5, "Árbol exótico traído de continentes lejanos", None),
            (6, 6, "Árbol caído formando un puente o barrera natural", None),
            (7, 7, "Círculo natural de flores con fragancia narcótica", None),
            (8, 8, "Árbol frutal silvestre de sabor sobrenatural", None),
            (9, 9, "Flor gigante carnívora o bioluminiscente", None),
            (10, 10, "Seta gigante bajo cuya sombra descansan viajeros", None)
        ],
        manual_ref="Capítulo 2, pág. 18"
    )

    add_table(
        name="Landmarks Naturales: Flora y Vegetación B",
        category="Landmarks",
        desc="Matorrales, vetas medicinales, micelios y árboles huecos.",
        formula="1d10",
        rows=[
            (1, 1, "Árbol hueco habitado por un ermitaño o espíritu", None),
            (2, 2, "Matorral impenetrable que oculta una senda perdida", None),
            (3, 3, "Círculo de champiñones (Círculo de hadas protector o ilusorio)", None),
            (4, 4, "Proliferación micelial emitiendo esporas brillantes nocturnas", None),
            (5, 5, "Zona de plantas raras medicinales de gran valor comercial", None),
            (6, 6, "Arco formado por raíces gigantes de madera pétrea", None),
            (7, 7, "Matorral denso donde anidan aves rapaces nocturnas", None),
            (8, 8, "Veta de hierbas curativas que detienen venenos", None),
            (9, 9, "Alineación natural geométrica de árboles milenarios", None),
            (10, 10, "Planta gigantesca llena de agua potable cristalina", None)
        ],
        manual_ref="Capítulo 2, pág. 18"
    )

    add_table(
        name="Landmarks Naturales: Agua e Hidrología",
        category="Landmarks",
        desc="Fuentes hídricas, ríos, lagos cristalinos y rápidos peligrosos.",
        formula="1d10",
        rows=[
            (1, 1, "Vado navegable y cruce comercial ancestral", None),
            (2, 2, "Manantial termal de aguas sulfurosas calientes", None),
            (3, 3, "Lago cristalino en cuyo fondo se vislumbran ruinas", None),
            (4, 4, "Estanque tranquilo de aguas puras y curativas", None),
            (5, 5, "Rápidos peligrosos que exigen pruebas de pericia náutica", None),
            (6, 6, "Río caudaloso de corriente traicionera", None),
            (7, 7, "Fuente de agua dulce brotando entre las piedras", None),
            (8, 8, "Arroyo cantarín de montaña con truchas plateadas", None),
            (9, 9, "Cascada impresionante ocultando una caverna tras el velo", None),
            (10, 10, "Cueva inundada de aguas negras y eco profundo", None)
        ],
        manual_ref="Capítulo 2, pág. 18"
    )

    add_table(
        name="Landmarks Naturales: Geología y Minerales A",
        category="Landmarks",
        desc="Pozos naturales, grietas, simas y vetas minerales expuestas.",
        formula="1d10",
        rows=[
            (1, 1, "Pozo o foso natural de fondo invisible", None),
            (2, 2, "Veta expuesta de metal precioso o mineral raro", None),
            (3, 3, "Barranco profundo de paredes escarpadas", None),
            (4, 4, "Grieta en la tierra que emite vapor caliente", None),
            (5, 5, "Aguja de piedra elevándose como un dedo acusador", None),
            (6, 6, "Agujero circular perfecto perforado en la roca viva", None),
            (7, 7, "Pedregal inestable con riesgo de derrumbe", None),
            (8, 8, "Sumidero tragándose las aguas del arroyo", None),
            (9, 9, "Escaleras de piedra desgastadas por millones de años", None),
            (10, 10, "Roca colosal aislada en medio del llano", None)
        ],
        manual_ref="Capítulo 2, pág. 18"
    )

    add_table(
        name="Landmarks Naturales: Geología y Formaciones B",
        category="Landmarks",
        desc="Formas zoomorfas, abismos, cráteres, lava y arcos pétreos.",
        formula="1d10",
        rows=[
            (1, 1, "Roca colosal con forma esculpida de animal durmiente", None),
            (2, 2, "Cueva profunda de boca amenazante", None),
            (3, 3, "Chasm / Abismo infranqueable que divide la región", None),
            (4, 4, "Cráter de impacto meteórico vidriado", None),
            (5, 5, "Proliferación cristalina que refleja la luz lunar", None),
            (6, 6, "Cristal gigante resonando armónicos al viento", None),
            (7, 7, "Poza de lava hirviente o brea burbujeante", None),
            (8, 8, "Poza de barro burbujeante con emanaciones sulfurosas", None),
            (9, 9, "Arco de piedra natural bajo el que pasa el camino", None),
            (10, 10, "Puente de piedra natural cruzando el desfiladero", None)
        ],
        manual_ref="Capítulo 2, pág. 18"
    )

    add_table(
        name="Landmarks Naturales: Fauna y Estructuras Animales",
        category="Landmarks",
        desc="Nidos colosales, presas, osamentas y rastros animales.",
        formula="1d10",
        rows=[
            (1, 1, "Cementerio de animales con cientos de osamentas ordenadas", None),
            (2, 2, "Hormiguero gigante de altura humana con túneles activos", None),
            (3, 3, "Presa de castores colosal formando un pantano artificial", None),
            (4, 4, "Esqueleto o exoesqueleto intacto de un animal titánico", None),
            (5, 5, "Nido de ave gigante abandonado sobre un risco", None),
            (6, 6, "Concha de caracol colosal usada como refugio por viajeros", None),
            (7, 7, "Galerías subterráneas excavadas por bestias excavadoras", None),
            (8, 8, "Bosque cubierto por miles de cuervos silenciosos", None),
            (9, 9, "Territorio de caza marcado con garras en los troncos", None),
            (10, 10, "Claro saqueado y desolado tras el paso de una manada", None)
        ],
        manual_ref="Capítulo 2, pág. 18"
    )

    # 4. CHAPTER 3: SETTLEMENTS & NAMES
    add_table(
        name="Generador de Nombres de Asentamientos (Estructura)",
        category="Asentamientos y Urbano",
        desc="Combina elementos procedimentales para crear topónimos medievales auténticos.",
        formula="1d30",
        rows=[
            (1, 1, "[Edificio] + [Banco] (ej. Robin Bank, Forge Bank)", None),
            (2, 2, "[Sustantivo] + [Bailía/Bourg] (ej. Orchid Bourg, Wolf Bourg)", None),
            (3, 3, "[Título] + [Paso] + [Ciudad] (ej. Knight Pass City, Duke Pass)", None),
            (4, 4, "[Sustantivo de Árbol] + [Madriguera/Burrow] (ej. Oak Burrow)", None),
            (5, 5, "[Nombre Antiguo] + [Camino/Road] (ej. Ilia Road, Tristan Way)", None),
            (6, 6, "[Nombre de Santo/Héroe] + [Villa] (ej. Bernard Ville, Saint Claire)", None),
            (7, 7, "[Nombre Femenino] + [Cascada/Fall] (ej. Fanny Fall, Karen Fall)", None),
            (8, 8, "[Adjetivo] + [Valle/Dale] (ej. Green Dale, Silver Vale)", None),
            (9, 9, "[Color] + [Pico/Peak] (ej. White Peak, Red Tor)", None),
            (10, 10, "[Animal] + [Vado/Ford] (ej. Oxen Ford, Boar Ford)", None),
            (11, 11, "[Sustantivo Sagrado] + [Puerto/Haven] (ej. Angel Haven)", None),
            (12, 12, "[Nombre]-junto-al-mar (ej. Dun-by-the-sea, Oakhaven-on-sea)", None),
            (13, 15, "Nombre Élfico o Ancestral con sufijos -or, -iel, -dor", None),
            (16, 18, "Nombre Enano o Minero con sufijos -bar, -grim, -hold", None),
            (19, 21, "[Adjetivo de Forja] + [Aldea] (ej. Black Forge, Iron Spire)", None),
            (22, 25, "[Color/Metal] + [Pino/Bosque] (ej. Gold Pine, Bronze Wood)", None),
            (26, 30, "Topónimo Feudal compuesto: [Prefijo Nobiliario] + [Dominio]", None)
        ],
        manual_ref="Capítulo 3, pág. 28"
    )

    add_table(
        name="Aldeas (Hamlets): Edificio Principal",
        category="Asentamientos y Urbano",
        desc="El centro neurálgico alrededor del cual viven 10 a 30 campesinos.",
        formula="1d12",
        rows=[
            (1, 1, "Cervecería o viñedo comunal con barricas de roble", None),
            (2, 2, "Capilla o ermita dedicada al santo protector local", None),
            (3, 3, "Granja o rancho fortificado para guardar ganado", None),
            (4, 4, "Manor o casa solariega de un hidalgo rural", None),
            (5, 5, "Molino de agua o viento moliendo grano de la comarca", None),
            (6, 6, "Entrada a mina rústica de carbón, plomo o hierro", None),
            (7, 7, "Aserradero impulsado por corriente de río", None),
            (8, 8, "Puesto de comercio y trueque para caravanas", None),
            (9, 9, "Taberna del camino con establo y comida caliente", "Generador de Tabernas: Menú y Bebida"),
            (10, 10, "Puesto de peaje en el puente o desfiladero", None),
            (11, 11, "Campo de torneos o palestra de arqueros campesinos", None),
            (12, 12, "Torre de vigía y empalizada de troncos", None)
        ],
        manual_ref="Capítulo 3, pág. 32"
    )

    # 5. CHAPTER 4: DUNGEONS & LAIRS
    add_table(
        name="Naturaleza de la Guarida (Lairs)",
        category="Mazmorras y Guaridas",
        desc="Tipo de ocupantes que habitan el refugio natural o ruina.",
        formula="1d6",
        rows=[
            (1, 3, "Guarida de Bestias o Monstruos Salvajes (Osos, arañas gigantes, lobos)", None),
            (4, 5, "Guarida de Criaturas Inteligentes (Orcos, goblins, bandidos, trolls)", None),
            (6, 6, "Guarida de Criatura Épica Legendaria (Dragón, quimera o licántropo)", "Generador de Dragones: Color y Tipo")
        ],
        manual_ref="Capítulo 4, pág. 59"
    )

    add_table(
        name="Ubicación de la Guarida",
        category="Mazmorras y Guaridas",
        desc="Emplazamiento geográfico donde se oculta la entrada a la guarida.",
        formula="1d12",
        rows=[
            (1, 1, "Cueva natural profunda en la ladera de la colina", None),
            (2, 2, "Mina abandonada con maderos podridos y vagonetas rotas", None),
            (3, 3, "Ruina milenaria devorada por la maleza", None),
            (4, 4, "Sima o grieta volcánica emitiendo ceniza y calor", None),
            (5, 5, "Árbol gigante hueco en lo más denso del bosque", None),
            (6, 6, "Pantano hediondo oculto tras cortinas de musgo", None),
            (7, 7, "Cripta profanada bajo un antiguo cementerio", None),
            (8, 8, "Cabaña derruida que esconde un sótano secreto", None),
            (9, 9, "Bajo los arcos de un puente de piedra colosal", None),
            (10, 10, "Caverna marina accesible solo con marea baja", None),
            (11, 11, "Isla solitaria en medio de un lago brumoso", None),
            (12, 12, "Acantilado rocoso escarpado accesible solo trepando", None)
        ],
        manual_ref="Capítulo 4, pág. 60"
    )

    add_table(
        name="Corte Transversal y Arquitectura de Mazmorra",
        category="Mazmorras y Guaridas",
        desc="Disposición vertical y niveles del complejo subterráneo.",
        formula="1d6",
        rows=[
            (1, 2, "Tipo A: Mazmorra Lineal (Un solo nivel continuo descendente)", "Generador de Secciones de Mazmorra (d20)"),
            (3, 5, "Tipo B: Mazmorra Multinivel (2 a 4 niveles conectados por escaleras o pozos)", "Generador de Secciones de Mazmorra (d20)"),
            (6, 6, "Tipo C: Complejo en Red (Cámaras concéntricas interconectadas con pasadizos secretos)", "Generador de Secciones de Mazmorra (d20)")
        ],
        manual_ref="Capítulo 4, pág. 64"
    )

    add_table(
        name="Generador de Secciones de Mazmorra (d20)",
        category="Mazmorras y Guaridas",
        desc="Determina qué se encuentra al abrir una puerta o doblar una esquina.",
        formula="1d20",
        rows=[
            (1, 5, "Pasillo Recto despejado (continúa 1d6 × 10 pies)", None),
            (6, 8, "Pasillo con Giro o Cruce (Intersección en T o giro de 90°)", None),
            (9, 12, "Habitación Vacía (Mobiliario destruido, telarañas o polvo)", None),
            (13, 15, "Habitación con Enemigos y Guardia armada de la mazmorra", None),
            (16, 17, "Habitación con Trampa activa de presión, agujas o glifo arcano", "Trampas de Mazmorra"),
            (18, 19, "Habitación con Tesoro oculto o botín de saqueadores", None),
            (20, 20, "👑 Cámara Especial o Guarida del Jefe / Reliquia Mayor", None)
        ],
        manual_ref="Capítulo 4, pág. 70"
    )

    add_table(
        name="Trampas de Mazmorra",
        category="Mazmorras y Guaridas",
        desc="Peligros mecánicos y arcanos diseñados para detener intrusos.",
        formula="1d12",
        rows=[
            (1, 1, "Foso con estacas envenenadas bajo losa falsa", None),
            (2, 2, "Dardos o virotes disparados desde orificios en la pared", None),
            (3, 3, "Glifo arcano de fuego o relámpago al pisar la runa", None),
            (4, 4, "Gas soporífero o tóxico llenando la sala al cerrar la puerta", None),
            (5, 5, "Bloque de piedra colosal descendiendo para aplastar o sellar", None),
            (6, 6, "Cuchillas pendulares cortando el pasillo en intervalos rítmicos", None),
            (7, 7, "Suelo engrasado resbaladizo empujando hacia un abismo", None),
            (8, 8, "Inundación rápida de agua o arena desde el techo", None),
            (9, 9, "Alarma sónica o campana ensordecedora alertando al complejo", None),
            (10, 10, "Rueda trituradora de piedra rodando por la rampa", None),
            (11, 11, "Paredes móviles que se cierran inexorablemente", None),
            (12, 12, "Trampa de teletransporte a una celda inundada", None)
        ],
        manual_ref="Capítulo 4, pág. 80"
    )

    # 6. CHAPTER 5: WORLD GENERATORS
    add_table(
        name="Escudos de Armas: Forma del Escudo",
        category="Generadores de Mundo",
        desc="Silueta heráldica tradicional de la facción o casa noble.",
        formula="1d6",
        rows=[
            (1, 1, "Escudo Francés (Clásico rectangular con punta inferior)", None),
            (2, 2, "Escudo Español (Borde inferior totalmente redondeado)", None),
            (3, 3, "Escudo Lombardo / Cometa (Alargado tradicional de caballería)", None),
            (4, 4, "Escudo Inglés con muesca para la lanza de justa", None),
            (5, 5, "Escudo Circular / Broquel de torneo o guardia", None),
            (6, 6, "Escudo Diamante / Rombo de linaje aristocrático", None)
        ],
        manual_ref="Capítulo 5, pág. 112"
    )

    add_table(
        name="Escudos de Armas: Esmalte y Color de Campo",
        category="Generadores de Mundo",
        desc="El metal o color principal del fondo del blasón.",
        formula="1d10",
        rows=[
            (1, 1, "Oro (Or) — Metal noble y regio", None),
            (2, 2, "Plata (Argent) — Pureza y luz", None),
            (3, 3, "Gules (Rojo sangre) — Valor marcial y sacrificio", None),
            (4, 4, "Azur (Azul cobalto) — Lealtad y soberanía", None),
            (5, 5, "Sable (Negro) — Duelo, firmeza y constancia", None),
            (6, 6, "Sinople (Verde) — Abundancia, esperanza y naturaleza", None),
            (7, 7, "Púrpura (Múrice regio) — Majestad y clero supremo", None),
            (8, 8, "Bronce o Cuero envejecido", None),
            (9, 9, "Armiño o forro de piel heráldica", None),
            (10, 10, "Campo partido o ajedrezado bicolor", None)
        ],
        manual_ref="Capítulo 5, pág. 113"
    )

    add_table(
        name="Escudos de Armas: Carga y Símbolo Principal",
        category="Generadores de Mundo",
        desc="La figura central cargada sobre el escudo.",
        formula="1d20",
        rows=[
            (1, 1, "🦁 León rampante coronado", None),
            (2, 2, "🦅 Águila bicéfala imperial", None),
            (3, 3, "🐉 Dragón alado escupiendo fuego", None),
            (4, 4, "⚔️ Espadas cruzadas con guarnición de plata", None),
            (5, 5, "🏰 Torre almenada o castillo de tres torres", None),
            (6, 6, "☀️ Sol radiante con dieciséis rayos", None),
            (7, 7, "🌙 Luna creciente entre estrellas", None),
            (8, 8, "🐺 Lobo aullando de perfil", None),
            (9, 9, "🌹 Rosa heráldica con hojas espinosas", None),
            (10, 10, "👑 Corona regia con rubíes incrustados", None),
            (11, 11, "⚒️ Yunque y martillo de forja", None),
            (12, 12, "🐍 Serpiente enroscada en un báculo", None),
            (13, 13, "🦅 Grifo rampante con garras doradas", None),
            (14, 14, "🌳 Roble milenario con raíces expuestas", None),
            (15, 15, "🔨 Martillo de guerra de dos manos", None),
            (16, 16, "🗝️ Llaves cruzadas del pontífice o tesoro", None),
            (17, 17, "✝️ Cruz trebolada o flordelisada", None),
            (18, 18, "💀 Calavera coronada con laurel", None),
            (19, 19, "🐉 Huiverno con cola de dardo", None),
            (20, 20, "⛵ Carabela navegando a velamen desplegado", None)
        ],
        manual_ref="Capítulo 5, pág. 114"
    )

    add_table(
        name="Generador de Dragones: Color y Tipo",
        category="Generadores de Mundo",
        desc="El linaje, elemento primordial y aliento destructor del dragón.",
        formula="1d6",
        rows=[
            (1, 1, "Rojo (Aliento de Fuego infernal incinerador)", "Generador de Dragones: Personalidad"),
            (2, 2, "Azul (Aliento de Rayo y tormenta eléctrica crepitante)", "Generador de Dragones: Personalidad"),
            (3, 3, "Verde (Aliento de Gas Venenoso y miasma de cloro)", "Generador de Dragones: Personalidad"),
            (4, 4, "Negro (Aliento de Ácido sulfúrico corrosivo)", "Generador de Dragones: Personalidad"),
            (5, 5, "Blanco (Aliento de Escarcha glacial y ventisca)", "Generador de Dragones: Personalidad"),
            (6, 6, "Dorado (Aliento de Fuego Sagrado y gas de debilidad)", "Generador de Dragones: Personalidad")
        ],
        manual_ref="Capítulo 5, pág. 121"
    )

    add_table(
        name="Generador de Dragones: Personalidad",
        category="Generadores de Mundo",
        desc="Motivación, temperamento y conducta de la sierpe.",
        formula="1d6",
        rows=[
            (1, 1, "Arrogante y filósofo: exige tributos de acertijos y debate intelectual", None),
            (2, 2, "Sediento de sangre e implacable: arrasa comarcas enteras por puro deleite", None),
            (3, 3, "Codicioso coleccionista: obsesionado con gemas preciosas y arte noble", None),
            (4, 4, "Territorial y paranoico: vigila cada milla de su cordillera con furia", None),
            (5, 5, "Solitario durmiente: duerme durante siglos y despierta famélico", None),
            (6, 6, "Manipulador político: controla nobles y reyes desde las sombras", None)
        ],
        manual_ref="Capítulo 5, pág. 122"
    )

    add_table(
        name="Generador de Tabernas: Menú y Bebida",
        category="Generadores de Mundo",
        desc="Especialidad culinaria, hospitalidad y precio del mesón.",
        formula="1d6",
        rows=[
            (1, 1, "Pobre: Estofado de nabos acuoso y cerveza agria (1 pc)", None),
            (2, 2, "Común: Asado de cerdo con patatas mantecosas y cerveza de malta (3 pc)", None),
            (3, 3, "Rústico: Sopa de trucha de río con hogaza de centeno y sidra espumosa (5 pc)", None),
            (4, 4, "Acomodado: Ciervo al vino tinto con pan blanco y cerveza de abadía (1 pp)", None),
            (5, 5, "Noble: Pato a la naranja con hierbas de palacio y vino especiado (3 pp)", None),
            (6, 6, "Exquisito: Jabalí glaseado con miel, trufas y vino de cosecha dorada (1 po)", None)
        ],
        manual_ref="Capítulo 5, pág. 136"
    )

    # 7. CHAPTER 6: MARITIME
    add_table(
        name="Características Oceánicas y Marítimas",
        category="Aventuras Marítimas",
        desc="Rasgos notables en los hexágonos marinos y costeros.",
        formula="1d20",
        rows=[
            (1, 2, "Isla Desierta rocosa con cocoteros y arroyo de agua dulce", None),
            (3, 4, "Arrecife de Coral Peligroso capaz de encallar y quebrar el casco", None),
            (5, 6, "Naufragio Antiguo visible a través de aguas cristalinas poco profundas", None),
            (7, 8, "Faro Abandonado sobre un islote azotado por las olas", None),
            (9, 10, "Zona de Niebla Perpetua donde las brújulas giran sin sentido", None),
            (11, 12, "Maelstrom o remolino gigante succionando navíos hacia el abismo", None),
            (13, 14, "Isla con Volcán Activo expulsando ceniza y ríos de lava", None),
            (15, 16, "Cementerio de Barcos formando un laberinto de maderos flotantes", None),
            (17, 18, "Banco de ballenas cantoras escoltando la proa", None),
            (19, 20, "Atolón místico donde el agua tiene propiedades curativas", None)
        ],
        manual_ref="Capítulo 6, pág. 152"
    )

    add_table(
        name="Encuentros en Alta Mar (d20)",
        category="Aventuras Marítimas",
        desc="Peligros, barcos y monstruos marinos al navegar.",
        formula="1d20",
        rows=[
            (1, 3, "Barco Pirata izando bandera de calavera buscando abordaje violento", None),
            (4, 6, "Nave Mercante dispuesta al intercambio comercial de especias y perlas", None),
            (7, 9, "Tempestad Oceánica colosal (prueba de marinería para evitar daños)", None),
            (10, 12, "Canto de Sirenas tentando a los marineros a lanzarse al oleaje", None),
            (13, 15, "Serpiente Marina o tiburones gigantes embistiendo el timón", None),
            (16, 18, "Barco Fantasma navegando contra el viento con tripulación esquelética", None),
            (19, 19, "¡Leviatán o Kraken emergiendo de las fosas submarinas!", None),
            (20, 20, "Isla Viviente Flotante (dorso de una tortuga ancestral milenaria)", None)
        ],
        manual_ref="Capítulo 6, pág. 153"
    )

    # 8. RESOLVE SUBTABLE IDS
    print(f"Total tables generated: {len(random_tables)}")
    print(f"Total entries generated: {len(table_entries)}")
    
    resolved_subtables = 0
    for e in table_entries:
        if e["subTableRef"]:
            ref_clean = e["subTableRef"].lower().strip()
            match_id = None
            for name_key, tid in table_name_to_id.items():
                if ref_clean in name_key or name_key in ref_clean:
                    match_id = tid
                    break
            if match_id:
                e["subTableId"] = match_id
                resolved_subtables += 1
                
    print(f"Successfully resolved {resolved_subtables} subtable connections!")

    return random_tables, table_entries

def main():
    print("=== STARTING INTEGRATION OF SANDBOX GENERATOR PACK ===")
    
    rules = build_system_rules()
    tables, entries = build_tables_and_entries()
    
    pack_dto = {
        "schemaVersion": 1,
        "tags": [
            {"id": -3001, "name": "Sandbox", "color": -14575885},
            {"id": -3002, "name": "Biomas", "color": -11751600},
            {"id": -3003, "name": "Facciones", "color": -769226},
            {"id": -3004, "name": "Urbano", "color": -16738657},
            {"id": -3005, "name": "Magia", "color": -6543440}
        ],
        "decks": [],
        "cards": [],
        "cardFaces": [],
        "cardStackTags": [],
        "cardTags": [],
        "tableBundles": [
            {
                "id": -3001,
                "name": "Sandbox Generator (Sistema Completo + Expansiones)",
                "description": "Compendio íntegro de Atelier Clandestin traducido al español: Libro Base, Biomes, Landmarks, Urban, Factions y Wizardry.",
                "sourceUri": "G:/Mi unidad/Vaults/Solo Rol/10 - Sistemas de Juego/1.Sandbox Generator",
                "createdAt": 1776500000000
            }
        ],
        "randomTables": tables,
        "tableEntries": entries,
        "randomTableTags": [],
        "sessions": [],
        "sessionDeckRefs": [],
        "sessionTableRefs": [],
        "drawEvents": [],
        "encounters": [],
        "encounterCreatures": [],
        "combatLog": [],
        "npcs": [],
        "npcTags": [],
        "wikiCategories": [],
        "wikiEntries": [],
        "referenceTables": [],
        "referenceRows": [],
        "referenceTableTags": [],
        "systemRules": rules,
        "systemRuleTags": [],
        "collections": [],
        "collectionResourceRefs": [],
        "tacticalMaps": [],
        "tacticalTokens": [],
        "tacticalMapPins": []
    }
    
    json_str = json.dumps(pack_dto, ensure_ascii=False, indent=2)
    OUTPUT_PACK.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_PACK.write_text(json_str, encoding="utf-8")
    
    print(f"Pack successfully written to: {OUTPUT_PACK}")
    print(f"Pack file size: {len(json_str):,} characters ({OUTPUT_PACK.stat().st_size:,} bytes)")
    print(f"Tables: {len(tables)} | Entries: {len(entries)} | Rules: {len(rules)}")
    print("=== SANDBOX GENERATOR PACK READY ===")

if __name__ == "__main__":
    main()
