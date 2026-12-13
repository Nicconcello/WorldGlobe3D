import sqlite3
import os

DB_NAME = "travel_catalog.db"

# Se esiste già un vecchio DB, lo eliminiamo per ricrearlo pulito
if os.path.exists(DB_NAME):
    os.remove(DB_NAME)

conn = sqlite3.connect(DB_NAME)
cursor = conn.cursor()

# CREAZIONE DELLO SCHEMA
cursor.executescript("""
        PRAGMA foreign_keys = ON;


        CREATE TABLE paese (
            codice TEXT PRIMARY KEY NOT NULL,
            nomeING TEXT NOT NULL,
            continente TEXT NOT NULL
        );

        CREATE TABLE citta (
            id INTEGER PRIMARY KEY NOT NULL,
            codicePaese TEXT NOT NULL,
            nome TEXT NOT NULL,
            latitudine REAL NOT NULL,
            longitudine REAL NOT NULL,
            numeroAbitanti INTEGER NOT NULL,
            FOREIGN KEY (codicePaese) REFERENCES paese(codice)
        );

        CREATE TABLE segnaPaese (
            codice TEXT PRIMARY KEY NOT NULL,
            data TEXT NOT NULL,
            voto INTEGER,
            FOREIGN KEY (codice) REFERENCES paese(codice)
        );

        CREATE TABLE segnaCitta (
            id INTEGER PRIMARY KEY NOT NULL,
            data TEXT NOT NULL,
            nota TEXT,
            FOREIGN KEY (id) REFERENCES citta(id)
        );

        """)


# POPOLAMENTO PAESI E COSTRUZIONE DIZIONARIO ISO-2 -> ISO-3
iso2_to_iso3 = {}
countries_to_insert = []

with open("countryInfo.txt", "r", encoding="utf-8") as f:
    for line in f:
        # Salta i commenti e le righe vuote
        if line.startswith("#") or not line.strip():
            continue
        
        cols = line.strip().split("\t")
        iso2 = cols[0].strip()
        iso3 = cols[1].strip()
        nomeING = cols[4].strip()
        continente = cols[8].strip()

        if iso2 and iso3:
            iso2_to_iso3[iso2] = iso3
            countries_to_insert.append((iso3, nomeING, continente))

cursor.executemany(
    "INSERT OR IGNORE INTO paese (codice, nomeING, continente) VALUES (?, ?, ?)",
    countries_to_insert
)

# POPOLAMENTO CITTÀ CON CONVERSIONE ISO
cities_to_insert = []

with open("cities15000.txt", "r", encoding="utf-8") as f:
    for line in f:
        if not line.strip():
            continue
        
        cols = line.strip().split("\t")
        id = int(cols[0])
        nome = cols[1].strip()
        lat = float(cols[4])
        lon = float(cols[5])
        iso2 = cols[8].strip()
        numeroAbitanti = int(cols[14]) if cols[14] else 0

        # Traduciamo IT -> ITA usando il dizionario creato al passo 2
        iso3 = iso2_to_iso3.get(iso2)
        if iso3:
            cities_to_insert.append((id, nome, iso3, lat, lon, numeroAbitanti))

cursor.executemany(
    "INSERT OR IGNORE INTO citta (id, nome, codicePaese, latitudine, longitudine, numeroAbitanti) VALUES (?, ?, ?, ?, ?, ?)",
    cities_to_insert
)

# 4. CREAZIONE INDICI PER RICERCHE ISTANTANEE (Autocompletamento)
cursor.executescript("""
    CREATE INDEX idx_cities_name ON citta(nome COLLATE NOCASE);
    CREATE INDEX idx_cities_population ON citta(numeroAbitanti DESC);
    CREATE INDEX idx_cities_country ON citta(codicePaese);
""")

conn.commit()

# SANITY CHECK AUTOMATICO
cursor.execute("SELECT COUNT(*) FROM paese")
print(f"Paesi inseriti: {cursor.fetchone()[0]}")

cursor.execute("SELECT COUNT(*) FROM citta")
print(f"Città inserite: {cursor.fetchone()[0]}")

cursor.execute("""
    SELECT id, nome, codicePaese, latitudine, longitudine, numeroAbitanti
    FROM citta 
    WHERE nome LIKE 'Rome%' 
    ORDER BY numeroAbitanti DESC LIMIT 3
""")
print("Test ricerca 'Rome':", cursor.fetchall())

conn.close()