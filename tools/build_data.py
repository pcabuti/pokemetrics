#!/usr/bin/env python3
"""Genera app/src/main/assets/pokedex.json: todos los Pokémon de las
generaciones 1 a 5 con sus datos por generación y la disponibilidad en
Pokémon Blanco.

Uso:  python3 tools/build_data.py <carpeta con los CSV de PokeAPI> <carpeta de Showdown> <salida.json>

Escribe también, junto a la salida, learnsets.txt (qué aprende cada Pokémon
en cada juego).

Fuentes:
- PokeAPI (github.com/PokeAPI/pokeapi, data/v2/csv): especies, stats, tipos,
  habilidades (actuales y "past_*" por generación), evoluciones, Pokédex
  regionales, encuentros de Blanco y Negro, nombres en español; movimientos
  (nombres, descripciones, registro de cambios, MT/MO por juego) y qué
  aprende cada Pokémon en cada juego; habilidades con su descripción.
- Pokémon Showdown (paquete npm "pokemon-showdown"; la carpeta tiene los
  sd_moves_<gen>.json que saca tools/showdown_moves.js): los datos de combate
  de cada movimiento en cada generación, cruzados con los de PokeAPI (ver
  "movimientos" más abajo); y los sd_items_<gen>.json de
  tools/showdown_items.js: los objetos de cada generación (Gen 2-5) y su
  código, con el que se comprueba lo curado en ITEM_POWER.
- Curado a mano (ver CURADO más abajo), contrastado con guías de Blanco/Negro
  (Thonky, Bulbapedia, WikiDex, Serebii): fase de cada lugar (antes o después
  de la Liga), el Bosque Blanco, las apariciones masivas, los eventos, etc.
"""
import csv
import hashlib
import json
import os
import re
import sys
from collections import defaultdict

SRC = sys.argv[1]
SD_DIR = sys.argv[2]
OUT = sys.argv[3]
ES = '7'
MAX_GEN = 5
MAX_SPECIES = 649


def rd(name):
    with open(os.path.join(SRC, name + '.csv'), encoding='utf-8') as f:
        return list(csv.DictReader(f))


def toint(v):
    return int(v) if v not in (None, '') else None


# ---------------------------------------------------------------- tablas base
species = {int(r['id']): r for r in rd('pokemon_species') if int(r['id']) <= MAX_SPECIES}
pokemon = {int(r['id']): r for r in rd('pokemon')}
forms = rd('pokemon_forms')
vgroups = {int(r['id']): r for r in rd('version_groups')}
vg_gen = {k: int(v['generation_id']) for k, v in vgroups.items()}
type_ids = {int(r['id']): r['identifier'] for r in rd('types')}
type_es = {int(r['type_id']): r['name'] for r in rd('type_names') if r['local_language_id'] == ES}
abilities = {int(r['id']): r for r in rd('abilities')}
ability_es = {int(r['ability_id']): r['name'] for r in rd('ability_names') if r['local_language_id'] == ES}
items = {int(r['id']): r['identifier'] for r in rd('items')}
item_es = {int(r['item_id']): r['name'] for r in rd('item_names') if r['local_language_id'] == ES}
moves = {int(r['id']): r['identifier'] for r in rd('moves')}
move_es = {int(r['move_id']): r['name'] for r in rd('move_names') if r['local_language_id'] == ES}
locations = {int(r['id']): r for r in rd('locations')}
species_es = {int(r['pokemon_species_id']): r for r in rd('pokemon_species_names') if r['local_language_id'] == ES}
form_es = {int(r['pokemon_form_id']): r for r in rd('pokemon_form_names') if r['local_language_id'] == ES}
egg_groups = {int(r['id']): r['identifier'] for r in rd('egg_groups')}
egg_es = {int(r['egg_group_id']): r['name'] for r in rd('egg_group_prose') if r['local_language_id'] == ES}
colors = {int(r['id']): r['identifier'] for r in rd('pokemon_colors')}
color_es = {int(r['pokemon_color_id']): r['name'] for r in rd('pokemon_color_names') if r['local_language_id'] == ES}
growth = {int(r['id']): r['identifier'] for r in rd('growth_rates')}
GROWTH_ES = {
    'slow': 'Lento', 'medium': 'Medio', 'fast': 'Rápido', 'medium-slow': 'Parabólico',
    'slow-then-very-fast': 'Errático', 'fast-then-very-slow': 'Fluctuante',
}

# Los 17 tipos de las generaciones 1-5 (sin Hada).
TYPES = [type_ids[i] for i in range(1, 18)]

# ---------------------------------------------------------------- tabla de tipos
efficacy = defaultdict(lambda: 100)
for r in rd('type_efficacy'):
    efficacy[(int(r['damage_type_id']), int(r['target_type_id']))] = int(r['damage_factor'])
past_eff = defaultdict(list)
for r in rd('type_efficacy_past'):
    past_eff[(int(r['damage_type_id']), int(r['target_type_id']))].append(
        (int(r['generation_id']), int(r['damage_factor'])))


def eff(a, d, gen):
    """Multiplicador (x100) del tipo a contra d en la generación gen."""
    cands = [(g, f) for g, f in past_eff.get((a, d), []) if g >= gen]
    if cands:
        return min(cands)[1]
    return efficacy[(a, d)]


chart = {}
for g in (1, 2):
    chart[str(g)] = [[eff(a, d, g) for d in range(1, 18)] for a in range(1, 18)]
# Comprobación: de la 2 a la 5 la tabla es la misma.
for g in (3, 4, 5):
    assert chart['2'] == [[eff(a, d, g) for d in range(1, 18)] for a in range(1, 18)]

# ---------------------------------------------------------------- por generación
cur_types = defaultdict(list)
for r in rd('pokemon_types'):
    cur_types[int(r['pokemon_id'])].append((int(r['slot']), int(r['type_id'])))
past_types = defaultdict(lambda: defaultdict(list))
for r in rd('pokemon_types_past'):
    past_types[int(r['pokemon_id'])][int(r['generation_id'])].append((int(r['slot']), int(r['type_id'])))


def types_in(pid, gen):
    pt = past_types.get(pid, {})
    gens = sorted(g for g in pt if g >= gen)
    src = pt[gens[0]] if gens else cur_types[pid]
    return [type_ids[t] for _, t in sorted(src)]


cur_stats = defaultdict(dict)
for r in rd('pokemon_stats'):
    cur_stats[int(r['pokemon_id'])][int(r['stat_id'])] = (int(r['base_stat']), int(r['effort']))
past_stats = defaultdict(lambda: defaultdict(list))
for r in rd('pokemon_stats_past'):
    past_stats[int(r['pokemon_id'])][int(r['stat_id'])].append(
        (int(r['generation_id']), int(r['base_stat']), int(r['effort'])))


def stat_in(pid, stat, gen):
    cands = sorted(c for c in past_stats.get(pid, {}).get(stat, []) if c[0] >= gen)
    if cands:
        return cands[0][1], cands[0][2]
    return cur_stats[pid].get(stat, (None, None))


def stats_in(pid, gen):
    """[PS, At, Def, AtEsp, DefEsp, Vel]; en la generación 1, AtEsp = DefEsp = Especial."""
    hp, atk, de, spa, spd, spe = (stat_in(pid, s, gen)[0] for s in (1, 2, 3, 4, 5, 6))
    if gen == 1:
        sp = stat_in(pid, 9, 1)[0]
        if sp is None:
            raise SystemExit(f'Falta el Especial de la gen 1 para {pid}')
        spa = spd = sp
    return [hp, atk, de, spa, spd, spe]


def evs_in(pid, gen):
    if gen < 3:
        return None
    return [stat_in(pid, s, gen)[1] for s in (1, 2, 3, 4, 5, 6)]


cur_abil = defaultdict(dict)
for r in rd('pokemon_abilities'):
    cur_abil[int(r['pokemon_id'])][int(r['slot'])] = int(r['ability_id'])
past_abil = defaultdict(lambda: defaultdict(list))
for r in rd('pokemon_abilities_past'):
    past_abil[int(r['pokemon_id'])][int(r['slot'])].append((int(r['generation_id']), toint(r['ability_id'])))


def abilities_in(pid, gen):
    """[(id, oculta)] en la generación gen (las habilidades llegan en la 3; las ocultas en la 5)."""
    if gen < 3:
        return []
    out = []
    for slot in (1, 2, 3):
        cands = sorted(c for c in past_abil.get(pid, {}).get(slot, []) if c[0] >= gen)
        aid = cands[0][1] if cands else cur_abil[pid].get(slot)
        if aid is None:
            continue
        if slot == 3 and gen < 5:
            continue
        if int(abilities[aid]['generation_id']) > gen:
            continue
        if any(a == aid for a, _ in out):
            continue
        out.append((aid, slot == 3))
    return out


# ---------------------------------------------------------------- qué entra
# Formas con stats/tipos/habilidades propias (las cosméticas, como Unown o
# Deerling, no son "pokemon" aparte en PokeAPI).
FORM_GEN = {}
for f in forms:
    pid = int(f['pokemon_id'])
    p = pokemon[pid]
    if int(p['species_id']) > MAX_SPECIES:
        continue
    vg = int(f['introduced_in_version_group_id'])
    if pid > 10000 and f['is_default'] == '1' and vg_gen[vg] <= MAX_GEN:
        FORM_GEN[pid] = (vg_gen[vg], f['is_battle_only'] == '1', int(f['id']), f['form_identifier'])

DEFAULT_FORM = {}
for f in forms:
    if f['is_default'] == '1':
        DEFAULT_FORM[int(f['pokemon_id'])] = int(f['id'])

entries = []
for sid in sorted(species):
    pids = [pid for pid, p in pokemon.items() if int(p['species_id']) == sid and
            (p['is_default'] == '1' or pid in FORM_GEN)]
    entries.extend(sorted(pids, key=lambda x: (pokemon[x]['is_default'] != '1', x)))


# ---------------------------------------------------------------- Pokédex regionales
DEXES = {2: 'kanto', 3: 'johto', 4: 'hoenn', 5: 'sinnoh', 6: 'sinnohPt', 7: 'johtoHGSS', 8: 'unova', 9: 'unova2'}
dex_numbers = defaultdict(dict)
for r in rd('pokemon_dex_numbers'):
    d = int(r['pokedex_id'])
    if d in DEXES:
        dex_numbers[int(r['species_id'])][DEXES[d]] = int(r['pokedex_number'])

# ---------------------------------------------------------------- evoluciones
SINNOH, UNOVA = 4, 5
REGION_GEN = {SINNOH: 4, UNOVA: 5}
LOCATION_ES = {
    'mt-coronet': 'Monte Corona', 'eterna-forest': 'Bosque Vetusto', 'sinnoh-route-217': 'Ruta 217',
    'chargestone-cave': 'Cueva Electrorroca', 'pinwheel-forest': 'Bosque Azulejo', 'twist-mountain': 'Monte Tuerca',
}
evo_rows = defaultdict(list)
for r in rd('pokemon_evolution'):
    sid = int(r['evolved_species_id'])
    if sid > MAX_SPECIES:
        continue
    if r['region_id']:
        continue  # formas regionales (Alola, Galar, Hisui...)
    if r['evolved_pokemon_form_id'] and int(r['evolved_pokemon_form_id']) > 10000 and \
            int(r['evolved_pokemon_form_id']) not in {v[2] for v in FORM_GEN.values()}:
        continue
    if r['required_pokemon_form_id']:
        rf = int(r['required_pokemon_form_id'])
        owner = next((int(f['pokemon_id']) for f in forms if int(f['id']) == rf), None)
        if owner is None or DEFAULT_FORM.get(owner) != rf or owner > 10000:
            continue
    evo_rows[sid].append(r)


def evo_valid(r, gen):
    vg = int(r['version_group_id'])
    if vg_gen[vg] > gen:
        return False
    if r['location_id']:
        reg = toint(locations[int(r['location_id'])]['region_id'])
        if REGION_GEN.get(reg) != gen:
            return False
    if r['minimum_beauty'] and gen >= 5:
        return False  # sin concursos: Feebas pasa a evolucionar con Escama Bella
    return True


TIME_ES = {'day': 'de día', 'night': 'de noche', 'dusk': 'al atardecer'}


def evo_text(r):
    """(categoría, nivel, texto) de un método de evolución."""
    trig = int(r['evolution_trigger_id'])
    lv = toint(r['minimum_level'])
    item = toint(r['trigger_item_id'])
    held = toint(r['held_item_id'])
    tod = r['time_of_day']
    parts = []
    cat = 'other'
    if trig == 1:  # subir de nivel
        if lv:
            parts.append(f'Nivel {lv}')
            cat = 'level'
        else:
            parts.append('Subir de nivel')
        if r['minimum_happiness']:
            parts.append('con mucha amistad')
            cat = 'friendship'
        if r['minimum_beauty']:
            parts.append(f'con belleza {r["minimum_beauty"]} o más')
        if held:
            parts.append(f'equipado con {item_es[held]}')
            cat = 'item'
        if r['known_move_id']:
            parts.append(f'sabiendo {move_es[int(r["known_move_id"])]}')
        if r['known_move_type_id']:
            parts.append(f'sabiendo un movimiento de tipo {type_es[int(r["known_move_type_id"])]}')
        if r['location_id']:
            loc = LOCATION_ES[locations[int(r['location_id'])]['identifier']]
            target = species[int(r['evolved_species_id'])]['identifier']
            if target == 'leafeon':
                parts.append(f'cerca de la Roca Musgo ({loc})')
            elif target == 'glaceon':
                parts.append(f'cerca de la Roca Hielo ({loc})')
            elif target in ('magnezone', 'probopass'):
                parts.append(f'en el campo magnético de {loc}')
            else:
                parts.append(f'en {loc}')
        if r['party_species_id']:
            parts.append(f'con {species_es[int(r["party_species_id"])]["name"]} en el equipo')
        if r['relative_physical_stats']:
            parts.append({'1': 'si Ataque > Defensa', '0': 'si Ataque = Defensa',
                          '-1': 'si Ataque < Defensa'}[r['relative_physical_stats']])
    elif trig == 2:
        cat = 'trade'
        parts.append('Intercambio')
        if held:
            parts.append(f'equipado con {item_es[held]}')
        if r['trade_species_id']:
            parts.append(f'por un {species_es[int(r["trade_species_id"])]["name"]}')
    elif trig == 3:
        cat = 'item'
        parts.append(item_es[item])
    elif trig == 4:
        cat = 'other'
        parts.append('Nivel 20 de Nincada, con un hueco libre en el equipo y una Poké Ball en la mochila')
    else:
        raise SystemExit(f'Disparador de evolución inesperado: {trig}')
    if r['gender_id']:
        parts.append({'1': '(hembra)', '2': '(macho)'}[r['gender_id']])
    if tod:
        parts.append(TIME_ES[tod])
    if r['condition_expression']:
        parts.append('(al azar, 50 %)')
    return cat, lv, ' '.join(parts)


def evolutions_of(sid):
    """Métodos con los que se llega a sid, por tramos de generación."""
    first = int(species[sid]['generation_id'])
    out = []
    for g in range(first, MAX_GEN + 1):
        meths = []
        for r in evo_rows.get(sid, []):
            if evo_valid(r, g):
                c, lv, t = evo_text(r)
                m = {'c': c, 't': t}
                if lv:
                    m['lv'] = lv
                if m not in meths:
                    meths.append(m)
        if out and out[-1]['m'] == meths:
            out[-1]['g'][1] = g
        else:
            out.append({'g': [g, g], 'm': meths})
    return [o for o in out if o['m']]


# ================================================================= Pokémon Blanco
# CURADO: lugares de Teselia en Blanco/Negro: nombre en español (España),
# orden en la aventura y si solo se llega tras pasarse la historia (Liga y
# Ghetsis). Fuentes: WikiDex (nombres), Bulbapedia/Thonky (acceso).
PRE, POST, TRADE, NONE = 'pre', 'post', 'trade', 'none'
LOC = {
    # lugar: (nombre, orden, post)
    'nuvema-town': ('Pueblo Arcilla', 10, False),
    'unova-route-1': ('Ruta 1', 20, False),
    'unova-route-2': ('Ruta 2', 30, False),
    'striaton-city': ('Ciudad Gres', 40, False),
    'dreamyard': ('Solar de los Sueños', 50, False),
    'unova-route-3': ('Ruta 3', 60, False),
    'wellspring-cave': ('Cueva Manantial', 70, False),
    'nacrene-city': ('Ciudad Esmalte', 80, False),
    'pinwheel-forest': ('Bosque Azulejo', 90, False),
    'castelia-city': ('Ciudad Porcelana', 100, False),
    'unova-route-4': ('Ruta 4', 110, False),
    'desert-resort': ('Zona Desierto', 120, False),
    'relic-castle': ('Castillo Ancestral', 130, False),
    'unova-route-16': ('Ruta 16', 140, False),
    'lostlorn-forest': ('Bosque Perdidos', 150, False),
    'unova-route-5': ('Ruta 5', 160, False),
    'driftveil-drawbridge': ('Puente de Fayenza', 170, False),
    'driftveil-city': ('Ciudad Fayenza', 180, False),
    'cold-storage': ('Almacenes Frigoríficos', 190, False),
    'unova-route-6': ('Ruta 6', 200, False),
    'chargestone-cave': ('Cueva Electrorroca', 210, False),
    'unova-route-7': ('Ruta 7', 220, False),
    'celestial-tower': ('Torre de los Cielos', 230, False),
    # Surf: lo da Mirto a la entrada del Monte Tuerca (orden 240).
    'twist-mountain': ('Monte Tuerca', 240, False),
    'unova-route-17': ('Ruta 17', 242, False),
    'unova-route-18': ('Ruta 18', 243, False),
    'p2-laboratory': ('Laboratorio P+P', 244, False),
    'mistralton-cave': ('Cueva Loza', 245, False),
    'guidance-chamber': ('Estancia Orientación', 246, False),
    'icirrus-city': ('Ciudad Teja', 250, False),
    'dragonspiral-tower': ('Torre Duodraco', 260, False),
    'unova-route-8': ('Ruta 8', 270, False),
    'moor-of-icirrus': ('Pantano Teja', 275, False),
    'unova-route-9': ('Ruta 9', 280, False),
    'unova-route-10': ('Ruta 10', 290, False),
    'unova-victory-road': ('Calle Victoria', 300, False),
    'trial-chamber': ('Cámara de Pruebas', 305, False),
    'ns-castle': ('Palacio de N', 310, False),
    # Tras la historia (al este y algunos rincones):
    'unova-route-11': ('Ruta 11', 400, True),
    'village-bridge': ('Puente Villa', 405, True),
    'unova-route-12': ('Ruta 12', 410, True),
    'unova-route-13': ('Ruta 13', 420, True),
    'giant-chasm': ('Boquete Gigante', 425, True),
    'undella-town': ('Pueblo Arenisca', 430, True),
    'undella-bay': ('Bahía Arenisca', 435, True),
    'unova-route-14': ('Ruta 14', 440, True),
    'abundant-shrine': ('Santuario Abundancia', 445, True),
    'white-forest': ('Bosque Blanco', 450, True),
    'unova-route-15': ('Ruta 15', 455, True),
    'marvelous-bridge': ('Puente Progreso', 460, True),
    'challengers-cave': ("Gruta Superación", 470, True),
    'liberty-garden': ('Isla Libertad', 480, True),
}
SURF_ORDER = 240  # el Surf llega a la entrada del Monte Tuerca
# Formas de un sitio a las que solo se llega con Surf (lugar, zona, forma).
# Ruta 1: la hierba oscura está en la mitad oeste, a la que se va por el agua
# (Bulbapedia: "When the player acquires Surf they may travel westwards...";
# la Ruta 3 es "the first area where dark grass is accessible").
SURF_ONLY = {('unova-route-1', '', 'dark-grass')}
# Zonas concretas de un lugar que solo se abren tras la historia.
AREA_POST = {
    ('relic-castle', 'c'), ('relic-castle', 'd'),     # el Castillo entero, tras la Liga
    ('dreamyard', ''), ('dreamyard', 'b1f'),          # solo su hierba oscura (niveles 47-50), ver abajo
}
METHOD_ES = {
    'walk': 'Caminando', 'dark-grass': 'Hierba oscura', 'grass-spots': 'Hierba que se mueve',
    'cave-spots': 'Nube de polvo', 'bridge-spots': 'Sombra en el puente', 'surf': 'Surf',
    'surf-spots': 'Surf (agua agitada)', 'super-rod': 'Supercaña', 'super-rod-spots': 'Supercaña (agua agitada)',
    'static': 'Encuentro único', 'gift': 'Regalo', 'gift-egg': 'Huevo de regalo', 'npc-trade': 'Intercambio en el juego',
    'swarm': 'Aparición masiva', 'roaming': 'Errante', 'fossil': 'Revivir fósil', 'event': 'Evento',
}
SEASON_ES = {'season-spring': 'primavera', 'season-summer': 'verano', 'season-autumn': 'otoño', 'season-winter': 'invierno'}
SEASONS = ['season-spring', 'season-summer', 'season-autumn', 'season-winter']

unova_dex = {sid for sid, d in dex_numbers.items() if 'unova' in d}

slots = {int(r['id']): r for r in rd('encounter_slots')}
methods = {int(r['id']): r['identifier'] for r in rd('encounter_methods')}
areas = {int(r['id']): r for r in rd('location_areas')}
cond_vals = {int(r['id']): r['identifier'] for r in rd('encounter_condition_values')}
cond_map = defaultdict(list)
for r in rd('encounter_condition_value_map'):
    cond_map[int(r['encounter_id'])].append(cond_vals[int(r['encounter_condition_value_id'])])
pid_by_ident = {p['identifier']: pid for pid, p in pokemon.items()}
sid_by_ident = {s['identifier']: sid for sid, s in species.items()}

# CURADO: encuentros de PokeAPI que no valen tal cual en Blanco/Negro.
EVENT_ONLY = {'victini', 'zorua', 'zoroark', 'keldeo', 'meloetta', 'genesect'}  # Pase Libertad / Celebi o bestias de evento
STARTERS = {'snivy', 'tepig', 'oshawott'}
FOSSILS_BW = {'tirtouga', 'archen'}  # el Mochilero del Castillo Ancestral: uno de los dos


def encounter_records(version_id):
    """Encuentros de un juego: [(pokemon_id, registro)]."""
    out = []
    for e in rd('encounters'):
        if int(e['version_id']) != version_id:
            continue
        pid = int(e['pokemon_id'])
        ident = pokemon[pid]['identifier']
        sid = int(pokemon[pid]['species_id'])
        area = areas[int(e['location_area_id'])]
        loc = locations[int(area['location_id'])]['identifier']
        aid = area['identifier']
        m = methods[int(slots[int(e['encounter_slot_id'])]['encounter_method_id'])]
        conds = cond_map.get(int(e['id']), [])
        if species[sid]['identifier'] in EVENT_ONLY:
            continue
        if loc == 'dragonspiral-tower' and aid == '7f':
            continue  # Zekrom/Reshiram si el equipo y la caja están llenos: el mismo de la historia
        if 'special-encounter-couldnt-capture-before' in conds:
            continue
        rec = {'loc': loc, 'area': aid, 'm': m, 'lv': [int(e['min_level']), int(e['max_level'])],
               'seasons': [c for c in conds if c in SEASON_ES]}
        post = False
        note = None
        order = LOC[loc][1] if loc in LOC else None
        if loc not in LOC:
            if ident.startswith(('tornadus', 'thundurus')):
                # PokeAPI lo pone en un lugar equivocado: es errante, tras la 8.ª medalla.
                rec.update(loc='roaming', m='roaming')
                note = 'Errante por Teselia (tras la 8.ª medalla, en la casa de la Ruta 7)'
                order = 285
            else:
                raise SystemExit(f'Lugar sin curar: {loc} ({ident})')
        else:
            post = LOC[loc][2]
        if (loc, aid) in AREA_POST:
            # En el Solar de los Sueños solo es de después la hierba oscura (niv. 47-50).
            if loc != 'dreamyard' or m == 'dark-grass':
                post = True
        if m in ('super-rod', 'super-rod-spots'):
            post = True  # la Supercaña (la única caña) la da Handsome tras la historia
        if 'defeated-ghetsis' in conds:
            post = True
        if loc == 'dreamyard' and m == 'static':
            post = True  # el Musharna de los viernes, tras la historia
            note = 'Los viernes, tras la historia'
        if (m in ('surf', 'surf-spots') or (loc, aid, m) in SURF_ONLY) and order is not None:
            order = max(order, SURF_ORDER)
        if m == 'npc-trade':
            give = [c[len('trade-'):] for c in conds if c.startswith('trade-')]
            if give:
                note = f'Das un {species_es[sid_by_ident[give[0]]]["name"]}'
        if m == 'gift' and loc == 'nacrene-city' and aid == 'nacrene-museum':
            fossil = [c[len('item-'):] for c in conds if c.startswith('item-')][0]
            rec['m'] = 'fossil'
            note = f'Revivir el {item_es[next(i for i, v in items.items() if v == fossil)]} en el Museo'
            if species[sid]['identifier'] not in FOSSILS_BW:
                post = True  # los fósiles antiguos: un Operario del Monte Tuerca, tras la historia
                note += ' (el fósil lo da un Operario del Monte Tuerca, uno al día)'
            else:
                note += ' (el Mochilero del Castillo Ancestral te deja elegir Tapa o Pluma)'
                order = 130
        if loc == 'nuvema-town' and m == 'gift':
            note = 'Inicial: la Profesora Encina te deja elegir uno de los tres'
        if loc == 'dreamyard' and m == 'gift':
            note = 'Te lo regalan si tu inicial es débil a él (el resto, en la hierba que se mueve)'
        rec['post'] = post
        rec['ord'] = order + (500 if post and order < 400 else 0)
        rec['note'] = note
        out.append((pid, rec))
    return out


# CURADO: lo que PokeAPI no tiene.
WHITE_FOREST = ['abra', 'aron', 'azurill', 'bagon', 'bellsprout', 'budew', 'elekid', 'gastly', 'happiny',
                'hoppip', 'lotad', 'machop', 'magby', 'magnemite', 'mareep', 'nidoran-f', 'nidoran-m', 'oddish',
                'pidgey', 'porygon', 'ralts', 'rhyhorn', 'seedot', 'shinx', 'slakoth', 'starly', 'togepi',
                'trapinch', 'whismur', 'wurmple']
WHITE_FOREST_SURF = ['corphish', 'lotad', 'surskit', 'wooper']
SWARMS_BOTH = {'farfetchd': 1, 'wynaut': 2, 'hippopotas': 4, 'smeargle': 5, 'sentret': 7, 'croagunk': 8,
               'tyrogue': 10, 'doduo': 12, 'shuppet': 13, 'yanma': 14, 'mankey': 15, 'pineco': 16,
               'exeggcute': 18}
SWARMS_WHITE = {'illumise': 3, 'minun': 6, 'poochyena': 9, 'paras': 11}
SWARMS_BLACK = {'volbeat': 3, 'plusle': 6, 'houndour': 9, 'shroomish': 11}


def extra_records(version):
    out = []
    if version == 'white':
        for ident in WHITE_FOREST:
            out.append((pid_by_ident[ident], {'loc': 'white-forest', 'area': '', 'm': 'walk', 'lv': [5, 5],
                                              'seasons': [], 'post': True, 'ord': 450,
                                              'note': 'Según quién viva en el Bosque Blanco'}))
        for ident in WHITE_FOREST_SURF:
            out.append((pid_by_ident[ident], {'loc': 'white-forest', 'area': '', 'm': 'surf', 'lv': [5, 5],
                                              'seasons': [], 'post': True, 'ord': 450,
                                              'note': 'Según quién viva en el Bosque Blanco'}))
    swarms = dict(SWARMS_BOTH)
    swarms.update(SWARMS_WHITE if version == 'white' else SWARMS_BLACK)
    for ident, route in swarms.items():
        loc = f'unova-route-{route}'
        out.append((pid_by_ident[ident], {'loc': loc, 'area': '', 'm': 'swarm', 'lv': [15, 55], 'seasons': [],
                                          'post': True, 'ord': LOC[loc][1] + (500 if LOC[loc][1] < 400 else 0),
                                          'note': 'Aparición masiva (la anuncian en las casetas de las rutas)'}))
    return out


def best_phase(phases):
    order = [PRE, POST, TRADE, NONE]
    return min(phases, key=order.index) if phases else NONE


# Familias evolutivas (gen 5) y quién es la base de cría.
pre_of = {sid: toint(s['evolves_from_species_id']) for sid, s in species.items()}
children = defaultdict(list)
for sid, p in pre_of.items():
    if p:
        children[p].append(sid)
INCENSE = {'munchlax': 'full-incense', 'wynaut': 'lax-incense', 'azurill': 'sea-incense', 'mantyke': 'wave-incense',
           'happiny': 'luck-incense', 'chingling': 'pure-incense', 'bonsly': 'rock-incense',
           'mime-jr': 'odd-incense', 'budew': 'rose-incense'}
egg_of = defaultdict(list)
for r in rd('pokemon_egg_groups'):
    egg_of[int(r['species_id'])].append(egg_groups[int(r['egg_group_id'])])


def descendants(sid):
    out = []
    for c in children.get(sid, []):
        out.append(c)
        out.extend(descendants(c))
    return out


def egg_base(sid):
    """Lo que sale del huevo al criar sid: la base de su familia (sin el bebé que pide incienso)."""
    b = sid
    while pre_of.get(b):
        p = pre_of[b]
        if species[p]['is_baby'] == '1' and species[p]['identifier'] in INCENSE:
            break
        b = p
    return b


def availability(records, gen, regional, starters, fossils, incense_phase):
    """Disponibilidad de cada especie en un juego, a partir de sus encuentros.

    records: [(pokemon_id, registro)] (los registros con 'extra' se enseñan pero
    no cuentan: la ranura GBA de la Gen 4); gen: la del juego (evoluciones y
    especies que existen); regional: la Pokédex regional (sin la Nacional, que
    llega tras la historia, no sale nada de fuera); starters/fossils: las
    familias que se eligen; incense_phase: la fase mínima de criar un bebé con
    incienso (en Blanco, tras la historia; en Perla, se encuentran antes).
    """
    recs = defaultdict(list)
    for pid, rec in records:
        sid = int(pokemon[pid]['species_id'])
        if sid not in regional and not rec.get('extra'):
            rec['post'] = True
            if rec['ord'] < 400:
                rec['ord'] += 500
        recs[pid].append(rec)

    def direct_phase(pid):
        if not recs.get(pid):
            return None
        return PRE if any(not r['post'] for r in recs[pid]) else POST

    # El valor de cada especie (forma por defecto) y cómo se llega.
    res = {}  # sid -> dict(ph, how(list), lv, ord, choice)
    in_gen = [sid for sid in species if int(species[sid]['generation_id']) <= gen]
    for sid in in_gen:
        how = []
        ph = []
        lv = None
        order = None
        for p2 in [p for p, v in pokemon.items() if int(v['species_id']) == sid]:
            for r in recs.get(p2, []):
                how.append(r)
                if r.get('extra'):
                    continue
                ph.append(POST if r['post'] else PRE)
                lv = r['lv'][0] if lv is None else min(lv, r['lv'][0])
                order = r['ord'] if order is None else min(order, r['ord'])
        res[sid] = {'ph': best_phase(ph) if ph else None, 'how': how, 'lv': lv, 'ord': order, 'via': []}

    # Evolución (BW: generación 5) y cría, hasta que nada cambie.
    changed = True
    while changed:
        changed = False
        for sid in in_gen:
            cur = res[sid]
            # Por evolución desde la previa.
            p = pre_of.get(sid)
            if p and res[p]['ph'] in (PRE, POST, TRADE):
                for r in evo_rows.get(sid, []):
                    if not evo_valid(r, gen):
                        continue
                    cat, evlv, txt = evo_text(r)
                    if cat == 'trade':
                        ph = TRADE
                    else:
                        ph = res[p]['ph']
                    lvl = max(x for x in (res[p]['lv'] or 1, evlv or 0)) if res[p]['lv'] is not None else evlv
                    od = res[p]['ord']
                    via = ('evo', p, txt)
                    if _better(cur, ph, lvl, od, via):
                        changed = True
            # Por cría: lo que sale del huevo de alguien de la familia.
            for adult in [x for x in in_gen if egg_base(x) == sid and x != sid]:
                a = res[adult]
                if a['ph'] not in (PRE, POST):
                    continue
                if 'no-eggs' in egg_of[adult]:
                    continue
                ph = a['ph']
                note = None
                if species[sid]['is_baby'] == '1' and species[sid]['identifier'] in INCENSE:
                    ph = later_phase(ph, incense_phase)
                    note = INCENSE[species[sid]['identifier']]
                if species[adult]['gender_rate'] == '-1' and 'ditto' not in egg_of[adult]:
                    ph = later_phase(ph, res[sid_by_ident['ditto']]['ph'] or NONE)  # sin sexo: solo con Ditto
                if ph not in (PRE, POST):
                    continue
                via = ('egg', adult, note)
                if _better(cur, ph, 1, a['ord'], via):
                    changed = True
            # Bebés con incienso: la madre es la forma adulta.
            if species[sid]['is_baby'] == '1' and species[sid]['identifier'] in INCENSE:
                for adult in descendants(sid):
                    if adult not in res:
                        continue
                    a = res[adult]
                    if a['ph'] in (PRE, POST) and 'no-eggs' not in egg_of[adult]:
                        ph = later_phase(a['ph'], incense_phase)
                        if _better(cur, ph, 1, a['ord'], ('egg', adult, INCENSE[species[sid]['identifier']])):
                            changed = True
    # Elecciones de la partida: inicial y fósil.
    for sid in in_gen:
        root = sid
        while pre_of.get(root):
            root = pre_of[root]
        rident = species[root]['identifier']
        if rident in starters:
            res[sid]['choice'] = 'starter:' + rident
        if rident in fossils:
            res[sid]['choice'] = 'fossil:' + rident
    return res


def later_phase(a, b):
    """La fase que llega más tarde de las dos."""
    order = [PRE, POST, TRADE, NONE]
    return a if order.index(a) >= order.index(b) else b


def _better(cur, ph, lv, od, via):
    """Cambia cur si la nueva vía es mejor (fase antes, luego orden). Devuelve si cambió."""
    order = [PRE, POST, TRADE, NONE]
    if cur['ph'] is None or order.index(ph) < order.index(cur['ph']):
        cur['ph'] = ph
        cur['lv'] = lv
        cur['ord'] = od
        cur['via'] = [via]
        return True
    if ph == cur['ph']:
        changed = False
        if via not in cur['via'] and not any(v[:2] == via[:2] for v in cur['via']):
            cur['via'].append(via)
            changed = True
        if via[0] == 'egg':
            return changed  # criar no cambia el nivel ni el momento si ya se conseguía igual
        if od is not None and (cur['ord'] is None or od < cur['ord']):
            cur['ord'] = od
            changed = True
        if lv is not None and (cur['lv'] is None or lv < cur['lv']):
            cur['lv'] = lv
            changed = True
        return changed
    return False


white = availability(encounter_records(18) + extra_records('white'), 5, unova_dex, STARTERS, FOSSILS_BW, POST)
black = availability(encounter_records(17) + extra_records('black'), 5, unova_dex, STARTERS, FOSSILS_BW, POST)

# Landorus: hacen falta Tornadus (Negro) y Thundurus (Blanco) en el equipo.
for res, other in ((white, 'Tornadus'), (black, 'Thundurus')):
    lid = sid_by_ident['landorus']
    res[lid]['ph'] = TRADE
    for r in res[lid]['how']:
        r['note'] = f'Con Tornadus y Thundurus en el equipo (el {other} viene del otro juego)'

# Lo que no se consigue en Blanco pero sí en Negro: por intercambio.
for sid in species:
    w = white[sid]
    if w['ph'] in (None, NONE):
        if black[sid]['ph'] in (PRE, POST, TRADE):
            w['ph'] = TRADE
            w['ov'] = True  # sale en Negro
        else:
            w['ph'] = NONE


# ================================================================= Pokémon Perla
# CURADO: lugares de Sinnoh en Diamante/Perla (nombres de España, WikiDex) y su
# orden en la aventura, en la MISMA escala que Blanco (Progress en Query.kt):
# hasta 50 sin medallas, 80 con 1, 100 con 2, 150 con 3, 190 con 4, 230 con 5,
# 250 con 6, 284 con 7, 310 con 8 (Liga); tras la historia, 400 o más. Orden de
# los gimnasios en Diamante y Perla (no en Platino): Roco, Gardenia, Brega,
# Mananti, Fantina, Acerón, Inverna, Lectro. Fuentes: el recorrido de
# Bulbapedia (partes 1-33) y los lugares de altissimo1 (requisitos de MO).
# Las MO fuera de combate: Golpe Roca con la 1.ª medalla, Corte con la 2.ª,
# Vuelo con la 3.ª, Despejar con la 4.ª, Surf con la 5.ª, Fuerza con la 6.ª,
# Treparrocas con la 7.ª y Cascada con la 8.ª.
PEARL_LOC = {
    # lugar: (nombre, orden, post)
    'twinleaf-town': ('Pueblo Hojaverde', 5, False),
    'sinnoh-route-201': ('Ruta 201', 8, False),
    'verity-lakefront': ('Orilla Veraz', 10, False),
    'lake-verity': ('Lago Veraz', 12, False),
    'sandgem-town': ('Pueblo Arena', 14, False),
    'sinnoh-route-202': ('Ruta 202', 16, False),
    'jubilife-city': ('Ciudad Jubileo', 18, False),
    'sinnoh-route-204': ('Ruta 204', 20, False),
    'ravaged-path': ('Senda Desolada', 22, False),
    'sinnoh-route-203': ('Ruta 203', 24, False),
    'oreburgh-gate': ('Puerta Pirita', 26, False),
    'oreburgh-city': ('Ciudad Pirita', 28, False),
    'sinnoh-route-207': ('Ruta 207', 30, False),
    'oreburgh-mine': ('Mina Pirita', 32, False),
    # 1.ª medalla (Roco): 50
    'floaroma-town': ('Pueblo Aromaflor', 58, False),
    'sinnoh-route-205': ('Ruta 205', 60, False),
    'valley-windworks': ('Valle Eólico', 62, False),
    'floaroma-meadow': ('Prado Aromaflor', 63, False),
    'eterna-forest': ('Bosque Vetusto', 66, False),
    'eterna-city': ('Ciudad Vetusta', 72, False),
    'sinnoh-route-211': ('Ruta 211', 74, False),
    'mt-coronet': ('Monte Corona', 76, False),
    # 2.ª medalla (Gardenia): 80
    'old-chateau': ('Vieja Mansión', 82, False),
    'sinnoh-route-206': ('Ruta 206', 84, False),
    'wayward-cave': ('Cueva Extravío', 85, False),
    'sinnoh-route-208': ('Ruta 208', 88, False),
    'hearthome-city': ('Ciudad Corazón', 90, False),
    'amity-square': ('Plaza Amistad', 91, False),
    'sinnoh-route-209': ('Ruta 209', 92, False),
    'lost-tower': ('Torre Perdida', 94, False),
    'solaceon-town': ('Pueblo Sosiego', 95, False),
    'solaceon-ruins': ('Ruinas Sosiego', 96, False),
    'sinnoh-route-210': ('Ruta 210', 97, False),
    'sinnoh-route-215': ('Ruta 215', 98, False),
    'veilstone-city': ('Ciudad Rocavelo', 99, False),
    # 3.ª medalla (Brega): 100
    'sinnoh-route-214': ('Ruta 214', 105, False),
    'ruin-maniac-cave': ('Túnel del Ruinamaníaco', 106, False),
    'maniac-tunnel': ('Túnel del Ruinamaníaco', 107, False),
    'valor-lakefront': ('Orilla Valor', 110, False),
    'sinnoh-route-213': ('Ruta 213', 115, False),
    'pastoria-city': ('Ciudad Pradera', 120, False),
    'great-marsh': ('Gran Pantano', 125, False),
    # 4.ª medalla (Mananti): 150
    'sinnoh-route-212': ('Ruta 212', 155, False),
    'trophy-garden': ('Jardín Trofeo', 160, False),
    'celestic-town': ('Pueblo Caelestis', 170, False),
    # 5.ª medalla (Fantina): 190; el Surf ya se usa fuera de combate.
    'fuego-ironworks': ('Forja Fuego', 195, False),
    'sinnoh-route-219': ('Ruta 219', 200, False),
    'sinnoh-sea-route-220': ('Ruta 220', 202, False),
    'sinnoh-route-221': ('Ruta 221', 205, False),
    'sinnoh-route-218': ('Ruta 218', 210, False),
    'canalave-city': ('Ciudad Canal', 215, False),
    'iron-island': ('Isla Hierro', 225, False),
    # 6.ª medalla (Acerón): 230; Fuerza.
    'lake-valor': ('Lago Valor', 235, False),
    'sinnoh-route-216': ('Ruta 216', 242, False),
    'sinnoh-route-217': ('Ruta 217', 244, False),
    'acuity-lakefront': ('Orilla Agudeza', 246, False),
    'snowpoint-city': ('Ciudad Puntaneva', 248, False),
    # 7.ª medalla (Inverna): 250; Treparrocas.
    'lake-acuity': ('Lago Agudeza', 252, False),
    'spear-pillar': ('Columnas Lanza', 266, False),
    'sinnoh-route-222': ('Ruta 222', 270, False),
    'sunyshore-city': ('Ciudad Marina', 272, False),
    # 8.ª medalla (Lectro): 284; Cascada.
    'sinnoh-sea-route-223': ('Ruta 223', 290, False),
    'sinnoh-pokemon-league': ('Liga Pokémon', 295, False),
    'sinnoh-victory-road': ('Calle Victoria', 300, False),
    # Tras la historia (con la Pokédex Nacional):
    'sinnoh-route-224': ('Ruta 224', 410, True),
    'sendoff-spring': ('Fuente Despedida', 428, True),
    'turnback-cave': ('Cueva Retorno', 430, True),
    'snowpoint-temple': ('Templo Puntaneva', 440, True),
    'sinnoh-route-225': ('Ruta 225', 450, True),
    'sinnoh-sea-route-226': ('Ruta 226', 455, True),
    'sinnoh-route-227': ('Ruta 227', 460, True),
    'stark-mountain': ('Montaña Dura', 465, True),
    'sinnoh-route-228': ('Ruta 228', 470, True),
    'sinnoh-route-229': ('Ruta 229', 475, True),
    'resort-area': ('Zona Descanso', 480, True),
    'sinnoh-sea-route-230': ('Ruta 230', 485, True),
}
# Zonas de un lugar que se abren en otro momento: (orden, post).
PEARL_AREA = {
    ('lake-verity', 'after-galactic-intervention'): (237, False),  # tras la Biblioteca Canal (6 medallas)
    ('sinnoh-route-204', 'north-towards-floaroma-town'): (55, False),  # con Golpe Roca, por la Senda Desolada
    ('sinnoh-route-205', 'east-towards-eterna-city'): (70, False),
    ('sinnoh-route-210', 'west-towards-celestic-town'): (165, False),  # con la Poción Secreta (tras Mananti)
    ('sinnoh-route-211', 'east-towards-celestic-town'): (172, False),
    ('sinnoh-route-212', 'north-towards-hearthome-city'): (158, False),
    ('oreburgh-gate', 'b1f'): (52, False),  # con Golpe Roca
    ('wayward-cave', 'b1f'): (232, False),  # la zona secreta bajo el camino de bicis: con Fuerza
    ('mt-coronet', '1f-route-211'): (76, False),
    ('mt-coronet', '1f-route-207'): (87, False),
    ('mt-coronet', 'b1f'): (238, False),  # la parte norte: con Golpe Roca y Fuerza
    ('mt-coronet', '1f-route-216'): (240, False),
    ('mt-coronet', '2f'): (256, False),  # camino de las Columnas Lanza: con Surf y Treparrocas
    ('mt-coronet', '3f'): (257, False),
    ('mt-coronet', 'exterior-snowfall'): (258, False),
    ('mt-coronet', 'exterior-blizzard'): (259, False),
    ('mt-coronet', '4f'): (260, False),
    ('mt-coronet', '4f-small-room'): (261, False),
    ('mt-coronet', '5f'): (262, False),
    ('mt-coronet', '6f'): (263, False),
    ('mt-coronet', '1f-from-exterior'): (264, False),
    ('lake-valor', 'cavern'): (268, False),   # Azelf, tras las Columnas Lanza
    ('lake-acuity', 'cavern'): (268, False),  # Uxie, ídem
    ('sinnoh-victory-road', 'inside'): (415, True),  # la parte del fondo, hacia la Ruta 224
    ('sinnoh-victory-road', 'inside-b1f'): (415, True),
    ('sinnoh-victory-road', 'inside-exit'): (415, True),
}
PEARL_SURF = 191   # Medalla Reliquia (Fantina, la 5.ª)
PEARL_ROD = {'old-rod': 18, 'good-rod': 92}   # Caña Vieja: Ciudad Jubileo; Buena: Ruta 209; la Supercaña, en la Zona Combate (tras la historia)
PEARL_HONEY = 58   # la Miel se compra en Pueblo Aromaflor
DUAL_SLOT = {'slot2-ruby': 'Rubí', 'slot2-sapphire': 'Zafiro', 'slot2-emerald': 'Esmeralda',
             'slot2-firered': 'Rojo Fuego', 'slot2-leafgreen': 'Verde Hoja'}
DP_EVENT_ONLY = {'darkrai', 'shaymin', 'arceus', 'manaphy'}  # Carta Socio, Carta de Oak, Flauta Azur, Pokémon Ranger
DP_STARTERS = {'turtwig', 'chimchar', 'piplup'}
DP_FOSSIL = {13: 'armor-fossil', 12: 'skull-fossil'}  # antes de la Nacional, uno por juego (Serebii, Bulbapedia)
METHOD_ES.update({
    'old-rod': 'Caña Vieja', 'good-rod': 'Caña Buena', 'honey-tree': 'Árbol de miel',
    'radar': 'Pokéradar', 'feebas-tile-fishing': 'Pescando (en unas pocas casillas, que cambian cada día)',
})
sinnoh_dex = {sid for sid, d in dex_numbers.items() if 'sinnoh' in d}


def dp_records(version_id):
    """Encuentros de Diamante (12) o Perla (13): [(pokemon_id, registro)]."""
    out = []
    for e in rd('encounters'):
        if int(e['version_id']) != version_id:
            continue
        pid = int(e['pokemon_id'])
        sid = int(pokemon[pid]['species_id'])
        sident = species[sid]['identifier']
        area = areas[int(e['location_area_id'])]
        loc = locations[int(area['location_id'])]['identifier']
        aid = area['identifier']
        m = methods[int(slots[int(e['encounter_slot_id'])]['encounter_method_id'])]
        conds = cond_map.get(int(e['id']), [])
        if sident in DP_EVENT_ONLY:
            continue
        if 'other-regirock-regice-registeel-in-party' in conds:
            continue  # Regigigas: hacen falta Regirock, Regice y Registeel, que no están en Sinnoh
        note = None
        extra = False
        if loc == 'roaming-sinnoh':
            name, order, post = 'Errante por Sinnoh', 268, False
            m = 'roaming'
            if 'story-progress-cure-eldritch-nightmares' in conds:
                post = True
                note = 'Tras visitar la Isla Plenilunio (con la Pokédex Nacional)'
            else:
                note = 'Tras las Columnas Lanza: primero lo ves en la Caverna Veraz'
        else:
            if loc not in PEARL_LOC:
                raise SystemExit(f'Lugar de Sinnoh sin curar: {loc} ({sident})')
            name, order, post = PEARL_LOC[loc]
            if (loc, aid) in PEARL_AREA:
                order, post = PEARL_AREA[(loc, aid)]
        slot2 = [c for c in conds if c in DUAL_SLOT]
        gba = None
        if slot2:
            # Con un juego de GBA en la ranura de la DS: se enseña, pero no cuenta (hace falta otro juego).
            extra = True
            post = True
            gba = DUAL_SLOT[slot2[0]]
            note = f'Con Pokémon {gba} en la ranura de GBA de la DS (tras la Pokédex Nacional)'
        if 'radar-on' in conds:
            m = 'radar'
            post = True  # el Pokéradar llega con la Pokédex Nacional
        if 'swarm-yes' in conds:
            m = 'swarm'
            post = True  # las apariciones masivas empiezan con la Pokédex Nacional
        if 'story-progress-national-dex' in conds:
            post = True
        if any(c.startswith('great-marsh-daily-slot-') and c != 'great-marsh-daily-slot-none' for c in conds):
            note = 'Según el día: cambian cada día (se ven con los prismáticos de la entrada)'
        if 'backlot-mentioned' in conds:
            note = 'Uno distinto cada día: te lo dice el dueño de la Mansión Pokémon'
        if m == 'honey-tree':
            order = max(order, PEARL_HONEY)
            note = 'Untando Miel y volviendo al cabo de unas horas'
            if 'honey-tree-group-c' in conds:
                note = 'Untando Miel, solo en unos pocos árboles (distintos en cada partida)'
        if m in ('surf', 'surf-spots'):
            order = max(order, PEARL_SURF)
        if m in PEARL_ROD:
            order = max(order, PEARL_ROD[m])
        if m == 'super-rod':
            post = True
        if m == 'feebas-tile-fishing':
            order = max(order, PEARL_ROD['old-rod'])
        if m == 'npc-trade':
            give = [c[len('trade-'):] for c in conds if c.startswith('trade-')]
            note = f'Das un {species_es[sid_by_ident[give[0]]]["name"]}'
        if m == 'gift' and loc == 'oreburgh-city':
            fossil = [c[len('item-'):] for c in conds if c.startswith('item-')][0]
            if fossil in DP_FOSSIL.values() and fossil != DP_FOSSIL[version_id]:
                continue  # el fósil del otro juego
            m = 'fossil'
            fname = item_es[next(i for i, v in items.items() if v == fossil)]
            note = f'Revivir el {fname} (del Subsuelo) en el Museo Minero'
            if fossil == DP_FOSSIL[version_id]:
                order = 72  # el Kit Explorador, en Ciudad Vetusta
            else:
                post = True
                note += ': los antiguos salen tras la Pokédex Nacional'
        if m == 'gift' and loc == 'lake-verity':
            note = 'Inicial: eliges uno de los tres a orillas del Lago Veraz'
        if m == 'gift' and loc == 'hearthome-city':
            note = 'Regalo en Ciudad Corazón, con la Pokédex Nacional'
        if m == 'gift-egg' and loc == 'hearthome-city':
            note = 'Huevo de regalo, en la caseta oeste de Ciudad Corazón'
        if m == 'gift-egg' and loc == 'iron-island':
            order = 226
            note = 'Huevo de regalo, tras echar al Equipo Galaxia de la Isla Hierro'
        if m == 'static':
            note = {
                'drifloon': 'Los viernes, tras echar al Equipo Galaxia del Valle Eólico',
                'spiritomb': 'En la Torre Sagrada, con la Piedra Espíritu y tras hablar con 32 personas en el Subsuelo',
                'rotom': 'De noche, en la tele de la Vieja Mansión (con la Pokédex Nacional)',
                'palkia': 'En la historia, en las Columnas Lanza',
                'dialga': 'En la historia, en las Columnas Lanza',
                'uxie': 'En la Caverna Agudeza, tras las Columnas Lanza',
                'azelf': 'En la Caverna Valor, tras las Columnas Lanza',
                'heatran': 'Al fondo de la Montaña Dura',
            }.get(sident)
            if sident == 'drifloon':
                order = 64
            if sident == 'spiritomb':
                order = 93
                name = 'Ruta 209 (Torre Sagrada)'
        rec = {'loc': loc, 'where': name, 'area': aid, 'm': m, 'lv': [int(e['min_level']), int(e['max_level'])],
               'seasons': [c for c in conds if c in TIME_ES_COND], 'post': post, 'note': note, 'extra': extra}
        if gba:
            rec['gba'] = gba
        rec['ord'] = order + (500 if post and order < 400 else 0)
        out.append((pid, rec))
    # La ranura GBA solo cuenta donde cambia el Pokémon (si en la misma casilla ya sale sin ella, sobra).
    plain = {(pid, r['loc'], r['area'], r['m']) for pid, r in out if not r['extra']}
    out = [(pid, r) for pid, r in out if not r['extra'] or (pid, r['loc'], r['area'], r['m']) not in plain]
    # CURADO: Giratina no está en los encuentros de PokeAPI (Cueva Retorno, Nv. 70; Bulbapedia, parte 28).
    out.append((pid_by_ident['giratina-altered'], {
        'loc': 'turnback-cave', 'where': 'Cueva Retorno', 'area': '', 'm': 'static', 'lv': [70, 70], 'seasons': [],
        'post': True, 'note': 'Al fondo de la cueva, tras la Pokédex Nacional', 'extra': False, 'ord': 430}))
    return out


TIME_ES_COND = {'time-morning': 'por la mañana', 'time-day': 'de día', 'time-night': 'de noche'}
pearl = availability(dp_records(13), 4, sinnoh_dex, DP_STARTERS, set(), PRE)
diamond = availability(dp_records(12), 4, sinnoh_dex, DP_STARTERS, set(), PRE)
# Lo que no se consigue en Perla pero sí en Diamante: por intercambio.
for sid in pearl:
    w = pearl[sid]
    if w['ph'] in (None, NONE):
        if diamond[sid]['ph'] in (PRE, POST, TRADE):
            w['ph'] = TRADE
            w['ov'] = True
        else:
            w['ph'] = NONE


def how_text(rec):
    loc = rec['loc']
    name = rec.get('where') or ('Errante por Teselia' if loc == 'roaming' else LOC[loc][0])
    out = {'where': name, 'how': METHOD_ES[rec['m']], 'post': rec['post'], 'note': rec['note'], 'ord': rec['ord']}
    if rec.get('gba'):
        out['gba'] = rec['gba']
    return out


def season_text(conds):
    """"(primavera, verano)", "(de noche)"... vacío si vale en todas."""
    out = []
    for group, names in ((SEASONS, SEASON_ES), (list(TIME_ES_COND), TIME_ES_COND)):
        got = [x for x in group if x in conds]
        if got and set(got) != set(group):
            out += [names[x] for x in got]
    return ' (' + ', '.join(out) + ')' if out else ''


def game_entry(res, sid):
    w = res[sid]
    out = {'ph': w['ph']}
    if w.get('lv') is not None and w['ph'] in (PRE, POST):
        out['lv'] = w['lv']
    if w.get('ord') is not None and w['ph'] in (PRE, POST):
        out['ord'] = w['ord']
    # Encuentros directos, agrupados por lugar y método (juntando estaciones y niveles).
    groups = {}
    for rec in w['how']:
        t = how_text(rec)
        key = (t['where'], t['how'], t['note'], t['post'], t.get('gba'))
        g = groups.setdefault(key, {'t': t, 'lo': rec['lv'][0], 'hi': rec['lv'][1], 'seasons': set(), 'all': False})
        g['lo'] = min(g['lo'], rec['lv'][0])
        g['hi'] = max(g['hi'], rec['lv'][1])
        g['t']['ord'] = min(g['t']['ord'], rec['ord'])
        if rec['seasons']:
            g['seasons'].update(rec['seasons'])
        else:
            g['all'] = True
    out['how'] = []
    for g in sorted(groups.values(), key=lambda g: ('gba' in g['t'], g['t']['ord'], g['t']['where'])):
        t = g['t']
        t['lv'] = f"Nv. {g['lo']}" if g['lo'] == g['hi'] else f"Nv. {g['lo']}-{g['hi']}"
        if not g['all']:
            t['how'] += season_text(g['seasons'])
        del t['ord']
        if not t['note']:
            del t['note']
        out['how'].append(t)
    vias = []
    for v in w['via']:
        if v[0] == 'evo':
            vias.append({'k': 'evo', 'from': v[1], 't': v[2]})
        else:
            e = {'k': 'egg', 'from': v[1]}
            if v[2]:
                e['t'] = f'equipado con {item_es[next(i for i, x in items.items() if x == v[2])]}'
            vias.append(e)
    if vias:
        out['via'] = vias
    if w.get('choice'):
        out['choice'] = w['choice']
    if w.get('ov'):
        out['ov'] = True
    return out


# ================================================================= correcciones
# CURADO: donde PokeAPI no coincide con los datos de Pokémon Showdown
# (tools/check_showdown.js compara tipos, stats y habilidades de cada
# generación), manda Showdown.
ABILITY_ID = {r['identifier']: int(r['id']) for r in rd('abilities')}


def fix_stats(ident, gen, s):
    if ident == 'cryogonal' and gen <= 6:
        return [70, 50, 30, 95, 135, 105]  # PokeAPI cambia el Ataque en vez de la Defensa
    return s


def fix_abilities(ident, gen, ab):
    if ident in ('koffing', 'weezing') and gen < 7:
        return [(a, h) for a, h in ab if not h]  # Hedor (oculta) llega en la 7
    if ident == 'darmanitan-zen':
        return [(ABILITY_ID['zen-mode'], False)]  # forma de combate: solo Modo Daruma
    return ab


# ================================================================= movimientos
# Los juegos de las generaciones 1-5 (sin Colosseum ni XD), con su nombre.
VGS = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 14]
VG_INFO = {
    1: ('Rojo y Azul', 'R/A'), 2: ('Amarillo', 'Am'), 3: ('Oro y Plata', 'O/P'), 4: ('Cristal', 'Cr'),
    5: ('Rubí y Zafiro', 'Ru/Za'), 6: ('Esmeralda', 'Esm'), 7: ('Rojo Fuego y Verde Hoja', 'RF/VH'),
    8: ('Diamante y Perla', 'D/P'), 9: ('Platino', 'Pt'), 10: ('Oro HeartGold y Plata SoulSilver', 'HG/SS'),
    11: ('Negro y Blanco', 'N/B'), 14: ('Negro 2 y Blanco 2', 'N2/B2'),
}
vg_order = {k: int(v['order']) for k, v in vgroups.items()}
LAST_VG = {g: max((v for v in VGS if vg_gen[v] == g), key=lambda v: vg_order[v]) for g in range(1, 6)}
MAX_MOVE = 559

move_rows = {int(r['id']): r for r in rd('moves') if int(r['id']) <= MAX_MOVE}
move_log = defaultdict(list)
for r in rd('move_changelog'):
    move_log[int(r['move_id'])].append(r)
SD = {}
for g in range(1, MAX_GEN + 1):
    with open(os.path.join(SD_DIR, f'sd_moves_{g}.json'), encoding='utf-8') as f:
        SD[g] = json.load(f)


def papi_move(mid, g, col):
    """(valor, explícito) de PokeAPI en la generación g. El registro de cambios
    guarda el valor de ANTES del juego en que cambió; si no hay registro, el de hoy."""
    cands = [(vg_order[int(r['changed_in_version_group_id'])], r[col]) for r in move_log[mid]
             if r[col] != '' and vg_order[int(r['changed_in_version_group_id'])] > vg_order[LAST_VG[g]]]
    if cands:
        return min(cands)[1], True
    return move_rows[mid][col], False


def num(v):
    return None if v is None or v is True or v == '' else int(v)


# Potencia, precisión, PP y prioridad: si PokeAPI y Showdown no coinciden, vale
# el que lo fija para esa generación (el registro de cambios de PokeAPI o los
# datos propios de esa generación en Showdown); al otro le falta el cambio
# (a PokeAPI, p. ej., los PP de Recuperación de la Gen 9 o las prioridades de
# Protección y Velocidad Extrema antes de la Gen 5). Comprobado con
# Bulbapedia/veekun. Si los dos lo fijan y no coinciden, se decide aquí:
MOVE_FIX = {
    ('hidden-power', 'p'): {2: None, 3: None, 4: None, 5: None},  # 30-70 según los IVs
    ('punishment', 'p'): {4: None, 5: None},  # 60 y 20 más por cada mejora del rival
}
CAT = {'Physical': 'ph', 'Special': 'sp', 'Status': 'st'}
DAMAGE_CLASS = {1: 'st', 2: 'ph', 3: 'sp'}
TARGET = {
    'normal': 'one', 'any': 'any', 'adjacentFoe': 'foe', 'adjacentAlly': 'ally',
    'adjacentAllyOrSelf': 'allyOrSelf', 'allAdjacentFoes': 'foes', 'allAdjacent': 'adjacent',
    'self': 'self', 'allySide': 'allySide', 'foeSide': 'foeSide', 'all': 'field', 'allies': 'allies',
    'allyTeam': 'team', 'randomNormal': 'random', 'scripted': 'scripted',
}
# Características de Showdown que se enseñan, y desde qué generación tienen sentido.
FLAGS = {'contact': 3, 'sound': 3, 'punch': 4, 'protect': 2, 'reflectable': 3, 'snatch': 3,
         'charge': 1, 'recharge': 1, 'defrost': 2}


def fraction(nd):
    """Showdown guarda 1/3 como 33/100 en la Gen 5 y 1/4 como 25/100 en la 1-2."""
    from fractions import Fraction
    f = Fraction(nd[0], nd[1]).limit_denominator(4)
    assert abs(float(f) - nd[0] / nd[1]) < 0.01, nd
    return [f.numerator, f.denominator]


def move_in(mid, g):
    ident = move_rows[mid]['identifier']
    s = SD[g][str(mid)]
    t = type_ids[int(papi_move(mid, g, 'type_id')[0])]
    v = {'t': t}
    for f, col, sk in (('p', 'power', 'bp'), ('a', 'accuracy', 'acc'), ('pp', 'pp', 'pp'), ('pr', 'priority', 'pri')):
        pv, pe = papi_move(mid, g, col)
        pv, sv, se = num(pv), num(s[sk]), s['own'].get(sk, False)
        if f == 'p':  # 0/1 en Showdown: sin potencia fija (daño fijo o variable)
            pv = pv if pv and pv > 1 else None
            sv = sv if sv and sv > 1 else None
        fix = MOVE_FIX.get((ident, f), {})
        if g in fix:
            val = fix[g]
        elif pv == sv:
            val = pv
        elif se and not pe:
            val = sv
        elif pe and not se:
            val = pv
        else:
            raise SystemExit(f'Movimiento sin decidir: {ident} {f} gen {g}: PokeAPI {pv} / Showdown {sv}')
        if val is not None and not (f == 'pr' and val == 0):
            v[f] = val
    c = CAT[s['cat']]
    if (ident == 'hidden-power' and g in (2, 3)) or (ident == 'weather-ball' and g == 3):
        c = 'var'  # hasta la Gen 3, físico o especial según el tipo que tome
    elif g >= 4 and c != DAMAGE_CLASS[int(move_rows[mid]['damage_class_id'])]:
        raise SystemExit(f'Categoría distinta: {ident} gen {g}')
    v['c'] = c
    ch = s['chance']
    if ident == 'chatter':
        ch = {4: 31, 5: 10}[g]  # según el volumen de lo grabado: 1, 11 o 31 % (Gen 4); 0 o 10 % (Gen 5)
        v['chx'] = 1  # "hasta"
    if ch is not None and ch < 100:
        v['ch'] = ch
    if g >= 5 and s['chance'] is not None:
        v['sf'] = 1  # tiene efecto secundario: Potencia Bruta (Gen 5) lo potencia y se lo quita
    if g >= 3:
        v['tg'] = TARGET[s['target']]
    fx = [k for k in s['flags'] if k in FLAGS and g >= FLAGS[k]]
    if s.get('crit'):
        fx.append('crit')
    if s.get('ohko'):
        fx.append('ohko')
    if s.get('willCrit'):
        fx.append('alwaysCrit')
    if s.get('selfdestruct'):
        fx.append('faint')
    if fx:
        v['fx'] = sorted(fx)
    if s.get('multihit'):
        v['h'] = s['multihit']
    if s.get('drain'):
        v['dr'] = fraction(s['drain'])
    if s.get('recoil') and ident != 'struggle':
        v['rc'] = fraction(s['recoil'])
    if s.get('damage'):
        v['dmg'] = s['damage']
    if s.get('ii') and c != 'st' and ident != 'future-sight':
        v['ii'] = 1  # no le afectan las inmunidades de tipo (Sísmico en la Gen 1, Venganza...)
    lo, hi = TYPELESS.get(ident, (9, 0))
    if lo <= g <= hi:
        v['nt'] = 1  # daño sin tipo: ×1 contra todo
    ef = move_effects(ident, g, s)
    if ef:
        v['ef'] = ef
    vp = [grp for grp, moves in VARIABLE_POWER.items() if g >= moves.get(ident, 99)]
    if g >= 2 and 'minimize' in s['flags'] and 'position' not in vp:
        vp.append('position')  # doble contra quien usó Reducción (los de Showdown, por generación)
    if vp:
        v['vp'] = sorted(vp)
    for kind, moves in FIXED_DAMAGE.items():
        if g >= moves.get(ident, 99):
            v['fd'] = kind
    if g >= VARIABLE_TYPE.get(ident, 99):
        v['vt'] = 1
    nb = mechanic_keys(ident, g, s, v)
    if nb:
        v['nb'] = nb
    return v


# CURADO (Bulbapedia): daño sin tipo, ×1 contra todos (Forcejeo desde la Gen 2; desde la Gen 5, Premonición
# ya es psíquico de verdad: no afecta a los siniestros; Showdown lo marca como
# que ignora inmunidades porque las mira al golpear, no al usarlo).
TYPELESS = {'future-sight': (2, 4), 'doom-desire': (3, 4), 'beat-up': (2, 4), 'struggle': (2, 5)}


# CURADO: movimientos cuya potencia cambia según algo, agrupados por ese algo, y
# desde qué generación (Bulbapedia; contrastado con los de Showdown que calculan
# la potencia: basePowerCallback / onBasePower).
VARIABLE_POWER = {
    'weight': {'low-kick': 3, 'grass-knot': 4, 'heavy-slam': 5, 'heat-crash': 5},
    'hp': {'flail': 2, 'reversal': 2, 'eruption': 3, 'water-spout': 3, 'wring-out': 4, 'crush-grip': 4, 'brine': 4},
    'speed': {'gyro-ball': 4, 'electro-ball': 5},
    'boosts': {'stored-power': 5, 'punishment': 4},
    'weather': {'weather-ball': 3, 'solar-beam': 2},
    'status': {'facade': 3, 'smelling-salts': 3, 'wake-up-slap': 4, 'hex': 5, 'venoshock': 5},
    'item': {'acrobatics': 5, 'fling': 4, 'natural-gift': 4},
    'repeat': {'rollout': 2, 'ice-ball': 3, 'fury-cutter': 2, 'echoed-voice': 5, 'triple-kick': 2, 'spit-up': 3},
    'ally': {'round': 5, 'water-pledge': 5, 'fire-pledge': 5, 'grass-pledge': 5, 'fusion-flare': 5, 'fusion-bolt': 5},
    'turn': {'payback': 4, 'revenge': 3, 'avalanche': 4, 'assurance': 4, 'retaliate': 5, 'pursuit': 2},
    # Contra quien vuela (Vuelo, Bote, Caída Libre), cava, bucea o usó Reducción.
    'position': {'gust': 2, 'twister': 2, 'earthquake': 2, 'magnitude': 2, 'surf': 3, 'whirlpool': 3},
    'friendship': {'return': 2, 'frustration': 2},
    'pp': {'trump-card': 4},
    'random': {'magnitude': 2, 'present': 2},
    'ivs': {'hidden-power': 2},
    'team': {'beat-up': 2},
}
# CURADO: daño que no sale de la potencia.
FIXED_DAMAGE = {
    'fixed': {'sonic-boom': 1, 'dragon-rage': 1},
    'level': {'seismic-toss': 1, 'night-shade': 1, 'psywave': 1},
    'hp': {'super-fang': 1, 'endeavor': 3, 'final-gambit': 5},
    'counter': {'counter': 1, 'bide': 1, 'mirror-coat': 2, 'metal-burst': 4},
}
# CURADO: su tipo cambia (por los IVs, el clima, la baya, la tabla o el disco).
VARIABLE_TYPE = {'hidden-power': 2, 'weather-ball': 3, 'natural-gift': 4, 'judgment': 4, 'techno-blast': 5}

STATUS_FX = {'par': 'par', 'brn': 'brn', 'psn': 'psn', 'tox': 'psn', 'slp': 'slp', 'frz': 'frz'}
VOLATILE_FX = {'confusion': 'conf', 'flinch': 'flinch', 'attract': 'attract', 'yawn': 'slp',
               'partiallytrapped': 'trap', 'leechseed': 'heal',
               'taunt': 'restrict', 'encore': 'restrict', 'torment': 'restrict', 'disable': 'restrict',
               'embargo': 'restrict', 'healblock': 'restrict'}
SCREENS = {'reflect', 'lightscreen', 'safeguard', 'mist', 'luckychant', 'tailwind', 'wideguard', 'quickguard'}
HAZARDS = {'spikes', 'toxicspikes', 'stealthrock'}
# CURADO: lo que Showdown hace con código (sin datos) y hay que decir a mano.
EFFECTS_EXTRA = {
    'tri-attack': (2, ['par', 'brn', 'frz']),
    'curse': (2, ['up:atk', 'up:def', 'sdown:spe']),   # el de los que no son Fantasma
    'belly-drum': (2, ['up:atk']),
    'acupressure': (4, ['up:any']),                     # una al azar
    'defog': (4, ['down:evasion']),
    'mean-look': (1, ['trap']), 'block': (3, ['trap']), 'spider-web': (2, ['trap']),
    'mud-sport': (3, ['field']), 'water-sport': (3, ['field']),
    'aqua-ring': (4, ['heal']), 'ingrain': (3, ['heal']),
}
EFFECTS_NONE = {'secret-power'}  # depende del terreno


def move_effects(ident, g, s):
    """Los efectos de un movimiento en una generación, en claves cortas para filtrar."""
    if ident in EFFECTS_NONE:
        return []
    fx = s.get('fx', {})
    out = set()
    for st in fx.get('status', []):
        if st in STATUS_FX:
            out.add(STATUS_FX[st])
    for vo in fx.get('volatile', []) + fx.get('selfVolatile', []):
        if vo in VOLATILE_FX and not (vo in ('aquaring', 'ingrain')):
            out.add(VOLATILE_FX[vo])
    for b in fx.get('boosts', []):
        for who, stats in b.items():
            for stat, n in stats.items():
                if g == 1 and stat == 'spd':
                    stat = 'spa'  # en la Gen 1, Especial
                if who == 'self':
                    out.add(('up:' if n > 0 else 'sdown:') + stat)
                else:
                    out.add(('fup:' if n > 0 else 'down:') + stat)
    if 'heal' in s['flags'] or fx.get('heal') or s.get('drain'):
        out.add('heal')
    if fx.get('weather'):
        out.add('weather')
    sc = fx.get('sideCondition')
    if sc in SCREENS:
        out.add('screens')
    elif sc in HAZARDS:
        out.add('hazards')
    if fx.get('pseudoWeather'):
        out.add('field')
    if fx.get('selfSwitch'):
        out.add('switch')
    if fx.get('forceSwitch'):
        out.add('force')
    if fx.get('stallingMove'):
        out.add('protect')
    if ident in EFFECTS_EXTRA and g >= EFFECTS_EXTRA[ident][0]:
        out.update(EFFECTS_EXTRA[ident][1])
    return sorted(out)


# ---- Cómo funciona (0.8.0; suyo: "Quiero toda la información relacionada con su
# efecto en sus fichas"). Lo que hace cada movimiento en cada generación: los
# textos de Pokémon Showdown (MIT; `desc` de Dex.mod('genN')), traducidos a mano
# al castellano en tools/move_mechanics_es.json (clave: los 12 primeros del
# SHA-1 del texto en inglés; si Showdown cambia un texto, la construcción para).
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'move_mechanics_es.json'), encoding='utf-8') as f:
    MECH_ES = json.load(f)
# CURADO: lo que Showdown dice pensando en combates entre jugadores (Bulbapedia).
HOW_FIX = {
    'splash': {g: 'No hace nada.' for g in range(1, 6)},
    'whirlwind': {1: 'Contra un Pokémon salvaje, acaba el combate; contra un entrenador, falla.'},
    'roar': {1: 'Contra un Pokémon salvaje, acaba el combate; contra un entrenador, falla.'},
    # En la Gen 2 son los DV, y la potencia va de 31 a 70 (Bulbapedia; Showdown dice 30).
    'hidden-power': {2: 'El tipo y la potencia dependen de los valores individuales (DV) del usuario. La potencia '
                        'va de 31 a 70, y el tipo puede ser cualquiera menos Normal.'},
}
# CURADO (Showdown: Muro Mágico no deja perder PS por nada que no sea un ataque):
# lo que su texto no dice.
HOW_EXTRA = {
    'spikes': [(4, 5, 'A los que tienen la habilidad Muro Mágico no les quita PS.')],
    'stealth-rock': [(4, 5, 'A los que tienen la habilidad Muro Mágico no les quita PS.')],
    # Showdown: thawsTarget (Bulbapedia: desde la Gen 5).
    'scald': [(5, 5, 'Si el usuario está congelado, se descongela y lo usa; si el objetivo está congelado, lo '
                     'descongela.')],
}


def how_of(mid, first):
    """[[desde, hasta, texto]]: cómo funciona en cada tramo de generaciones."""
    ident = move_rows[mid]['identifier']
    out = []
    for g in range(first, MAX_GEN + 1):
        en = SD[g][str(mid)]['desc']
        es = HOW_FIX.get(ident, {}).get(g)
        if es is None:
            tr = MECH_ES.get(hashlib.sha1(en.encode()).hexdigest()[:12])
            if tr is None or tr['en'] != en:
                raise SystemExit(f'Sin traducir (tools/move_mechanics_es.json): {ident} gen {g}: {en}')
            es = tr['es']
        for lo, hi, extra in HOW_EXTRA.get(ident, []):
            if lo <= g <= hi:
                es += ' ' + extra
        if out and out[-1][2] == es and out[-1][1] == g - 1:
            out[-1][1] = g
        else:
            out.append([g, g, es])
    return out


# CURADO: los conceptos que salen en la ficha de los movimientos que los causan
# (o que dependen de ellos), por generación. Comprobado con el código de
# Showdown (data/conditions.ts y los de cada generación, mods/genN; el tipo
# del ataque y el del objetivo en los efectos secundarios de la Gen 1-2,
# mods/gen1|gen2/scripts.ts; isGrounded en sim/pokemon.ts) y, fuera de
# combate, con Bulbapedia.
MECHANICS = {
    'par': ('La parálisis', [
        (1, 1, 'Su Velocidad baja a la cuarta parte y, cada vez que va a actuar, tiene un 25 % de probabilidades '
               '(63/256) de no poder moverse. Un ataque que paraliza como efecto secundario no paraliza a los de '
               'su mismo tipo (Golpe Cuerpo no paraliza a los de tipo Normal). Sigue paralizado después del combate, '
               'hasta que se cure.'),
        (2, 2, 'Su Velocidad baja a la cuarta parte y, cada vez que va a actuar, tiene un 25 % de probabilidades '
               '(63/256) de no poder moverse. Sigue paralizado después del combate, hasta que se cure.'),
        (3, 3, 'Su Velocidad baja a la cuarta parte y, cada vez que va a actuar, tiene un 25 % de probabilidades de '
               'no poder moverse. No afecta a los que tienen la habilidad Flexibilidad. Sigue paralizado después '
               'del combate, hasta que se cure.'),
        (4, 4, 'Su Velocidad baja a la cuarta parte (salvo con la habilidad Pies Rápidos, que en cambio se la sube) '
               'y, cada vez que va a actuar, tiene un 25 % de probabilidades de no poder moverse (nunca con la '
               'habilidad Muro Mágico). No afecta a los que tienen la habilidad Flexibilidad. Sigue paralizado '
               'después del combate, hasta que se cure.'),
        (5, 5, 'Su Velocidad baja a la cuarta parte (salvo con la habilidad Pies Rápidos, que en cambio se la sube) '
               'y, cada vez que va a actuar, tiene un 25 % de probabilidades de no poder moverse. No afecta a los '
               'que tienen la habilidad Flexibilidad; los de tipo Eléctrico sí se pueden paralizar. Sigue '
               'paralizado después del combate, hasta que se cure.'),
    ]),
    'brn': ('La quemadura', [
        (1, 1, 'Pierde 1/16 de sus PS máximos después de cada uno de sus turnos y su Ataque cuenta la mitad. Los '
               'ataques de tipo Fuego no queman a los de tipo Fuego. Sigue quemado después del combate, hasta que '
               'se cure.'),
        (2, 2, 'Pierde 1/8 de sus PS máximos después de cada uno de sus turnos y su Ataque cuenta la mitad. Los '
               'ataques de tipo Fuego no queman a los de tipo Fuego (Triataque, que es de tipo Normal, sí). Sigue '
               'quemado después del combate, hasta que se cure.'),
        (3, 3, 'Pierde 1/8 de sus PS máximos al final de cada turno y sus ataques físicos hacen la mitad de daño '
               '(salvo con la habilidad Agallas, que en cambio le sube el Ataque). No afecta a los de tipo Fuego ni '
               'a los que tienen la habilidad Velo Agua. Sigue quemado después del combate, hasta que se cure.'),
        (4, 5, 'Pierde 1/8 de sus PS máximos al final de cada turno (la mitad con la habilidad Ignífugo; nada con '
               'Muro Mágico) y sus ataques físicos hacen la mitad de daño (salvo con la habilidad Agallas, que en '
               'cambio le sube el Ataque). No afecta a los de tipo Fuego ni a los que tienen la habilidad Velo '
               'Agua. Sigue quemado después del combate, hasta que se cure.'),
    ]),
    'psn': ('El envenenamiento', [
        (1, 1, 'Pierde 1/16 de sus PS máximos después de cada uno de sus turnos. No afecta a los de tipo Veneno. '
               'Fuera de combate, pierde 1 PS cada 4 pasos y puede llegar a debilitarse. Sigue envenenado después '
               'del combate, hasta que se cure.'),
        (2, 2, 'Pierde 1/8 de sus PS máximos después de cada uno de sus turnos. No afecta a los de tipo Veneno; a '
               'los de tipo Acero no les dan los movimientos de tipo Veneno, pero Doble Ataque sí puede '
               'envenenarlos. Fuera de combate, pierde 1 PS cada 4 pasos y puede llegar a debilitarse. Sigue '
               'envenenado después del combate, hasta que se cure.'),
        (3, 3, 'Pierde 1/8 de sus PS máximos al final de cada turno. No afecta a los de tipo Veneno o Acero ni a los '
               'que tienen la habilidad Inmunidad. Fuera de combate, pierde 1 PS cada 4 pasos y puede llegar a '
               'debilitarse. Sigue envenenado después del combate, hasta que se cure.'),
        (4, 4, 'Pierde 1/8 de sus PS máximos al final de cada turno (con la habilidad Antídoto, los recupera; con '
               'Muro Mágico, nada). No afecta a los de tipo Veneno o Acero ni a los que tienen la habilidad '
               'Inmunidad. Fuera de combate, pierde 1 PS cada 4 pasos; al quedarse con 1 PS, se cura. Sigue '
               'envenenado después del combate, hasta que se cure.'),
        (5, 5, 'Pierde 1/8 de sus PS máximos al final de cada turno (con la habilidad Antídoto, los recupera; con '
               'Muro Mágico, nada). No afecta a los de tipo Veneno o Acero ni a los que tienen la habilidad '
               'Inmunidad. Fuera de combate no pierde PS. Sigue envenenado después del combate, hasta que se cure.'),
    ]),
    'tox': ('El envenenamiento grave', [
        (1, 1, 'Pierde 1/16 de sus PS máximos la primera vez, 2/16 la segunda, 3/16 la tercera, y así cada vez '
               'más, después de cada uno de sus turnos. Al cambiarlo o acabar el combate, pasa a ser un '
               'envenenamiento normal. No afecta a los de tipo Veneno.'),
        (2, 2, 'Pierde 1/16 de sus PS máximos la primera vez, 2/16 la segunda, 3/16 la tercera, y así cada vez '
               'más, después de cada uno de sus turnos. Al cambiarlo o acabar el combate, pasa a ser un '
               'envenenamiento normal. No afecta a los de tipo Veneno ni de tipo Acero.'),
        (3, 3, 'Pierde 1/16 de sus PS máximos al final del primer turno, 2/16 al del segundo, 3/16 al del tercero, '
               'y así hasta 15/16. Al cambiarlo, la cuenta vuelve a empezar, pero sigue gravemente envenenado, '
               'también después del combate. No afecta a los de tipo Veneno o Acero ni a los que tienen la '
               'habilidad Inmunidad.'),
        (4, 4, 'Pierde 1/16 de sus PS máximos al final del primer turno, 2/16 al del segundo, 3/16 al del tercero, '
               'y así hasta 15/16 (con la habilidad Antídoto, en cambio, recupera 1/8 cada turno; con Muro Mágico, '
               'nada). Al cambiarlo, la cuenta vuelve a empezar, pero sigue gravemente envenenado, también después '
               'del combate. No afecta a los de tipo Veneno o Acero ni a los que tienen la habilidad Inmunidad.'),
        (5, 5, 'Pierde 1/16 de sus PS máximos al final del primer turno, 2/16 al del segundo, 3/16 al del tercero, '
               'y así hasta 15/16 (con la habilidad Antídoto, en cambio, recupera 1/8 cada turno; con Muro Mágico, '
               'nada). Al cambiarlo, la cuenta vuelve a empezar; al acabar el combate, pasa a ser un envenenamiento '
               'normal. No afecta a los de tipo Veneno o Acero ni a los que tienen la habilidad Inmunidad.'),
    ]),
    'slp': ('El sueño', [
        (1, 1, 'No puede actuar durante 1 a 7 turnos, al azar; el turno en que se despierta también lo pierde. '
               'Sigue dormido después del combate, hasta que se despierte o se cure.'),
        (2, 2, 'No puede actuar durante 1 a 6 turnos, al azar; el turno en que se despierta ya actúa. Dormido, '
               'puede usar Sonámbulo y Ronquido. Sigue dormido después del combate, hasta que se despierte o se '
               'cure.'),
        (3, 4, 'No puede actuar durante 1 a 4 turnos, al azar; el turno en que se despierta ya actúa. Con la '
               'habilidad Madrugar, se despierta el doble de rápido. No afecta a los que tienen la habilidad '
               'Insomnio o Espíritu Vital. Dormido, puede usar Sonámbulo y Ronquido. Sigue dormido después del '
               'combate, hasta que se despierte o se cure.'),
        (5, 5, 'No puede actuar durante 1 a 3 turnos, al azar; el turno en que se despierta ya actúa. Si se cambia, '
               'la cuenta vuelve a empezar cuando sale otra vez. Con la habilidad Madrugar, se despierta el doble '
               'de rápido. No afecta a los que tienen la habilidad Insomnio o Espíritu Vital. Dormido, puede usar '
               'Sonámbulo y Ronquido. Sigue dormido después del combate, hasta que se despierte o se cure.'),
    ]),
    'frz': ('La congelación', [
        (1, 1, 'No puede actuar y no se descongela solo: solo lo descongela recibir un ataque de tipo Fuego que '
               'pueda quemar, o que otro Pokémon use Niebla. Los ataques de tipo Hielo no congelan a los de tipo '
               'Hielo.'),
        (2, 2, 'No puede actuar. Al final de cada turno tiene un 10 % de probabilidades (25/256) de descongelarse; '
               'también lo descongela recibir un ataque de los que pueden quemar, o usar Rueda Fuego o Fuego '
               'Sagrado. Los ataques de tipo Hielo no congelan a los de tipo Hielo (Triataque, que es de tipo '
               'Normal, sí).'),
        (3, 5, 'No puede actuar, pero cada vez que va a hacerlo tiene un 20 % de probabilidades de descongelarse (y '
               'entonces actúa). También lo descongela recibir un ataque de tipo Fuego o usar uno de los '
               'movimientos que descongelan al usuario (Rueda Fuego, Fuego Sagrado...). No afecta a los de tipo '
               'Hielo ni a los que tienen la habilidad Escudo Magma, y con sol intenso nadie se congela.'),
    ]),
    'conf': ('La confusión', [
        (1, 2, 'Dura de 1 a 4 de sus turnos. Cada vez que va a actuar, la mitad de las veces se golpea a sí mismo en '
               'vez de hacerlo: un ataque de potencia 40, sin tipo, con su propio Ataque y su propia Defensa. Se '
               'le pasa al cambiarlo.'),
        (3, 5, 'Dura de 1 a 4 de sus turnos. Cada vez que va a actuar, la mitad de las veces se golpea a sí mismo en '
               'vez de hacerlo: un ataque de potencia 40, sin tipo, con su propio Ataque y su propia Defensa. Se '
               'le pasa al cambiarlo. No afecta a los que tienen la habilidad Ritmo Propio.'),
    ]),
    'flinch': ('Hacer retroceder', [
        (1, 2, 'Si el usuario actúa antes que el objetivo en ese turno, el objetivo pierde su turno. Si el objetivo '
               'ya ha actuado, no hace nada.'),
        (3, 3, 'Si el usuario actúa antes que el objetivo en ese turno, el objetivo pierde su turno. Si el objetivo '
               'ya ha actuado, no hace nada. No afecta a los que tienen la habilidad Fuerza Mental.'),
        (4, 5, 'Si el usuario actúa antes que el objetivo en ese turno, el objetivo pierde su turno. Si el objetivo '
               'ya ha actuado, no hace nada. No afecta a los que tienen la habilidad Fuerza Mental; con la '
               'habilidad Impasible, al retroceder le sube 1 nivel la Velocidad.'),
    ]),
    'ground': ('Tocar el suelo', [
        (3, 3, 'No tocan el suelo, y se libran, los de tipo Volador y los que tienen la habilidad Levitación.'),
        (4, 4, 'No tocan el suelo, y se libran, los de tipo Volador, los que tienen la habilidad Levitación y los '
               'que están bajo Levitón. Sí lo tocan, aunque sean así, si hay Gravedad, si llevan una Bola Férrea o '
               'si han usado Arraigo; y uno de tipo Volador que usa Respiro deja de serlo hasta el final del turno.'),
        (5, 5, 'No tocan el suelo, y se libran, los de tipo Volador, los que tienen la habilidad Levitación, los que '
               'llevan un Globo Helio y los que están bajo Levitón o Telequinesis. Sí lo tocan, aunque sean así, si '
               'hay Gravedad, si llevan una Bola Férrea, si han usado Arraigo o si les ha dado Antiaéreo; y uno de '
               'tipo Volador que usa Respiro deja de serlo hasta el final del turno.'),
    ]),
}
for _k, (_t, _rs) in MECHANICS.items():  # cada concepto, sin huecos ni solapes desde que existe
    assert all(_rs[i][1] + 1 == _rs[i + 1][0] for i in range(len(_rs) - 1)) and _rs[-1][1] == MAX_GEN, _k
# Los que no lo causan pero dependen de él.
MECH_RELATED = {
    'dream-eater': ['slp'], 'nightmare': ['slp'], 'sleep-talk': ['slp'], 'snore': ['slp'],
    'wake-up-slap': ['slp'], 'smelling-salts': ['par'], 'venoshock': ['psn'],
    'toxic-spikes': ['psn', 'tox'],
}
MECH_STATUS = ('par', 'brn', 'psn', 'slp', 'frz', 'conf', 'flinch')


def mechanic_keys(ident, g, s, v):
    """Los conceptos de MECHANICS que salen en su ficha en la generación [g]."""
    keys = [k for k in MECH_STATUS if k in v.get('ef', [])] + MECH_RELATED.get(ident, [])
    status = s.get('fx', {}).get('status', [])
    if 'tox' in status:  # el grave: el suyo, y el normal solo si también lo causa
        keys.append('tox')
        if 'psn' not in status and ident not in MECH_RELATED and 'psn' in keys:
            keys.remove('psn')
    if g >= 3 and (ident in ('spikes', 'toxic-spikes') or (v['t'] == 'ground' and v['c'] != 'st')):
        keys.append('ground')
    out = []
    for k in keys:
        if k not in out and any(lo <= g <= hi for lo, hi, _ in MECHANICS[k][1]):
            out.append(k)
    return out


def ranges(first, fn):
    """[{g: [desde, hasta], ...valores}] juntando las generaciones iguales."""
    out = []
    for g in range(first, MAX_GEN + 1):
        v = fn(g)
        if out and out[-1]['v'] == v:
            out[-1]['g'][1] = g
        else:
            out.append({'g': [g, g], 'v': v})
    return [dict(g=x['g'], **x['v']) for x in out]


def flavor(rows, key, vg=15):
    """Descripciones en español (las primeras que hay en PokeAPI son las de X/Y)."""
    out = {}
    for r in rows:
        if r['language_id'] == ES and int(r['version_group_id']) == vg:
            out[int(r[key])] = ' '.join(r['flavor_text'].split())
    return out


move_desc = flavor(rd('move_flavor_text'), 'move_id')
# CURADO: descripciones de X/Y que cuentan cómo funciona desde la Gen 6. Comparadas
# las de Negro/Blanco y X/Y en inglés, se deja el texto de X/Y con lo de la Gen 5.
DESC_GEN5 = {
    'string-shot': 'Lanza seda a los rivales y reduce su Velocidad.',
    'conversion': 'Cambia el tipo del usuario por el de uno de sus movimientos.',
    'sweet-scent': 'Un dulce aroma engatusa a los rivales, por lo que se reduce su Evasión. '
                   'En la hierba alta sirve para atraer a Pokémon salvajes.',
    'hidden-power': 'Movimiento cuyo tipo y potencia varían en función del Pokémon que lo usa.',
    'knock-off': 'Impide al objetivo usar el objeto que lleva durante el combate.',
    'mud-sport': 'El usuario esparce lodo a su alrededor, lo que debilita los movimientos de tipo '
                 'Eléctrico mientras siga en el combate.',
    'water-sport': 'El usuario se empapa en agua, lo que debilita los movimientos de tipo Fuego '
                   'mientras siga en el combate.',
    'chatter': 'Ataca con una onda sónica compuesta por palabras que ha aprendido y puede confundir '
               'al objetivo.',
    'wide-guard': 'Bloquea los ataques de objetivo múltiple lanzados contra tu equipo durante un turno. '
                  'Si se usa varias veces seguidas, es más fácil que falle.',
    'quick-guard': 'Protege a todo el equipo de los movimientos que se adelantan y atacan primero. '
                   'Si se usa varias veces seguidas, es más fácil que falle.',
    'incinerate': 'Llamas que golpean a los objetivos adyacentes. Si estos llevan bayas, se quemarán '
                  'y ya no se podrán usar.',
}

# MT y MO de cada juego.
machine_of = defaultdict(dict)
for r in rd('machines'):
    vg = int(r['version_group_id'])
    if vg in VGS:
        ident = items[int(r['item_id'])]
        machine_of[int(r['move_id'])][str(vg)] = ('MT' if ident.startswith('tm') else 'MO') + ident[2:]

out_moves = []
for mid in sorted(move_rows):
    r = move_rows[mid]
    first = int(r['generation_id'])
    ident = r['identifier']
    m = {'id': mid, 'k': ident, 'n': move_es[mid], 'g': first,
         'var': ranges(first, lambda g: move_in(mid, g)),
         'd': DESC_GEN5.get(ident, move_desc[mid]), 'how': how_of(mid, first)}
    if machine_of.get(mid):
        m['mt'] = machine_of[mid]
    out_moves.append(m)
assert len(out_moves) == MAX_MOVE

# ================================================================= habilidades
ability_desc = flavor(rd('ability_flavor_text'), 'ability_id')
# CURADO: como en los movimientos, lo de la Gen 6 quitado de la descripción de X/Y.
ABILITY_DESC_GEN5 = {
    'oblivious': 'Evita que el Pokémon sea atraído.',
    'suction-cups': 'Anula los movimientos que fuerzan el relevo.',
    'overcoat': 'Protege de la arena y el granizo.',
}
# CURADO: lo que cambió en la Gen 5 y la descripción (de la Gen 5) no cuenta.
# Fuentes: Bulbapedia, PokeAPI (ability_changelog).
ABILITY_NOTES = {
    'stench': [[3, 4, 'En la Gen 3 y 4 no tiene efecto en combate.']],
    'sturdy': [[3, 4, 'En la Gen 3 y 4 solo evita los movimientos fulminantes: no aguanta con 1 PS.']],
    'lightning-rod': [[3, 4, 'En la Gen 3 y 4 solo atrae los movimientos de tipo Eléctrico: '
                             'no los anula ni sube el At. Esp.']],
    'storm-drain': [[4, 4, 'En la Gen 4 solo atrae los movimientos de tipo Agua: no los anula ni sube el At. Esp.']],
    'plus': [[3, 4, 'En la Gen 3 y 4 solo funciona con un aliado que tenga Menos.']],
    'minus': [[3, 4, 'En la Gen 3 y 4 solo funciona con un aliado que tenga Más.']],
    'rough-skin': [[3, 3, 'En la Gen 3 quita 1/16 de los PS en vez de 1/8.']],
}
# ---- Cómo funciona cada habilidad (0.15.0, suyo: "A las habilidades les pasa lo
# mismo que les pasaba a la descripción del efecto de los movimientos. Es muy
# escueto y falta información. Asegúrate que todos los números salen"): los
# "desc" de Pokémon Showdown por generación (MIT; tools/showdown_abilities.js)
# traducidos A MANO en tools/ability_mechanics_es.json (clave: 12 primeros del
# SHA-1 del inglés; si Showdown cambia uno, la construcción para), con las
# mismas convenciones que los movimientos.
SD_AB = {}
for _g in (3, 4, 5):
    with open(os.path.join(SD_DIR, f'sd_abilities_{_g}.json'), encoding='utf-8') as _f:
        SD_AB[_g] = json.load(_f)
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'ability_mechanics_es.json'), encoding='utf-8') as _f:
    AB_MECH_ES = json.load(_f)
# CURADO: las que Showdown despacha con "No competitive use" (solo hacen algo
# fuera de combate, ver ABILITY_FIELD) y Fuga, que sí hace algo en combates
# contra salvajes (Bulbapedia).
_RUN_AWAY = ('Siempre puede huir de los combates contra Pokémon salvajes, aunque esté atrapado (Mal de Ojo, '
             'Atadura y los que son como ella, Sombra Trampa, Trampa Arena o Imán). No le sirve para cambiarse de '
             'Pokémon ni en los combates contra entrenadores.')
ABILITY_HOW_FIX = {
    'run-away': {3: _RUN_AWAY + ' Si se debilita en un combate contra un salvaje y huyes en vez de sacar a otro, '
                                'escapas seguro.',
                 4: _RUN_AWAY + ' Si se debilita en un combate contra un salvaje y huyes en vez de sacar a otro, '
                                'escapas seguro.',
                 5: _RUN_AWAY},
    'pickup': {3: 'En combate no hace nada.', 4: 'En combate no hace nada.'},
    'stench': {3: 'En combate no hace nada.', 4: 'En combate no hace nada.'},
    'illuminate': {g: 'En combate no hace nada.' for g in (3, 4, 5)},
    'honey-gather': {g: 'En combate no hace nada.' for g in (4, 5)},
}
# CURADO: lo que hacen fuera de combate (Bulbapedia; en la Gen 3, casi todo solo
# desde Esmeralda: en Rubí, Zafiro, Rojo Fuego y Verde Hoja solo Recogida,
# Hedor, Iluminación e Inmunidad). [desde, hasta, texto].
_LEAD = 'Si va el primero del equipo (aunque esté debilitado), '
_EMERALD = ' En la Gen 3, solo en Pokémon Esmeralda.'
def _field(text, emerald=True, since=3):
    out = []
    if since <= 3:
        out.append((3, 3, text + (_EMERALD if emerald else '')))
    out.append((max(since, 4), 5, text))
    return out
ABILITY_FIELD = {
    'pickup': [(3, 5, 'Al acabar un combate, si no lleva objeto, tiene un 10 % de probabilidades de recoger uno, '
                      'aunque no haya combatido. Desde Pokémon Esmeralda, lo que encuentra depende de su nivel: '
                      'cuanto más alto, mejores objetos.')],
    'honey-gather': [(4, 5, 'Al acabar un combate, si no lleva objeto, puede encontrar Miel: 5 % de probabilidades '
                            'hasta el nivel 10 y un 5 % más cada 10 niveles, hasta el 50 % entre los niveles 91 '
                            'y 100.')],
    'illuminate': [(3, 5, _LEAD + 'salen el doble de Pokémon salvajes.')],
    'stench': [(3, 3, _LEAD + 'salen la mitad de Pokémon salvajes (en la Pirámide Batalla de Esmeralda, un 25 % menos).'),
               (4, 5, _LEAD + 'salen la mitad de Pokémon salvajes.')],
    'immunity': [(3, 4, 'Fuera de combate, el veneno no le quita PS.')],
    'synchronize': _field(_LEAD + 'el Pokémon salvaje tiene un 50 % de probabilidades de tener su misma naturaleza '
                                  '(si no, la que salga al azar). No vale con los Pokémon errantes ni con los que te '
                                  'regalan.'),
    'cute-charm': _field(_LEAD + 'el Pokémon salvaje tiene 2/3 de probabilidades de ser del sexo contrario, si su '
                                 'especie puede ser macho o hembra.'),
    'magnet-pull': _field(_LEAD + '50 % de probabilidades de que el Pokémon salvaje sea de tipo Acero, si en la zona '
                                  'sale alguno.'),
    'static': _field(_LEAD + '50 % de probabilidades de que el Pokémon salvaje sea de tipo Eléctrico, si en la zona '
                             'sale alguno.'),
    'intimidate': _field(_LEAD + 'la mitad de las veces no salen los Pokémon salvajes que tengan 5 niveles o más '
                                 'por debajo del suyo.'),
    'keen-eye': _field(_LEAD + 'la mitad de las veces no salen los Pokémon salvajes que tengan 5 niveles o más '
                               'por debajo del suyo.'),
    'hustle': _field(_LEAD + 'sube un 50 % la probabilidad de que los Pokémon salvajes salgan con más nivel.'),
    'pressure': _field(_LEAD + 'sube un 50 % la probabilidad de que los Pokémon salvajes salgan con más nivel.'),
    'vital-spirit': _field(_LEAD + 'sube un 50 % la probabilidad de que los Pokémon salvajes salgan con más nivel.'),
    'flame-body': _field('Si está en el equipo, los huevos eclosionan en la mitad de pasos. No se suma con Escudo '
                         'Magma ni con otro Pokémon con la misma habilidad.'),
    'magma-armor': _field('Si está en el equipo, los huevos eclosionan en la mitad de pasos. No se suma con Cuerpo '
                          'Llama ni con otro Pokémon con la misma habilidad.'),
    'compound-eyes': _field(_LEAD + 'los Pokémon salvajes llevan objeto más a menudo: lo que llevan con un 50 %, '
                                    'un 5 % o un 1 % de probabilidades pasa al 60 %, al 20 % o al 5 %.'),
    'arena-trap': _field(_LEAD + 'salen el doble de Pokémon salvajes.'),
    'no-guard': _field(_LEAD + 'salen el doble de Pokémon salvajes.', since=4),
    'white-smoke': _field(_LEAD + 'salen la mitad de Pokémon salvajes.'),
    'quick-feet': _field(_LEAD + 'salen la mitad de Pokémon salvajes.', since=4),
    'sand-veil': _field(_LEAD + 'en las zonas con tormenta de arena salen la mitad de Pokémon salvajes.'),
    'snow-cloak': _field(_LEAD + 'en las zonas con nevada o ventisca salen la mitad de Pokémon salvajes.', since=4),
    'sticky-hold': _field(_LEAD + 'al pescar, pican más a menudo.'),
    'suction-cups': _field(_LEAD + 'al pescar, pican más a menudo.'),
}
# CURADO: los conceptos (MECHANICS) que se explican en su ficha (con (clave, desde) si no es desde siempre).
ABILITY_MECH = {
    'static': ['par'], 'limber': ['par'], 'quick-feet': ['par'],
    'flame-body': ['brn'], 'water-veil': ['brn'], 'heatproof': ['brn'], 'flare-boost': ['brn'], 'guts': ['brn'],
    'poison-point': ['psn'], 'immunity': ['psn'], 'poison-touch': ['psn'], 'toxic-boost': ['psn', 'tox'],
    'poison-heal': ['psn', 'tox'], 'effect-spore': ['psn', 'par', 'slp'], 'synchronize': ['brn', 'par', 'psn', 'tox'],
    'insomnia': ['slp'], 'vital-spirit': ['slp'], 'early-bird': ['slp'], 'bad-dreams': ['slp'],
    'magma-armor': ['frz'], 'own-tempo': ['conf'], 'tangled-feet': ['conf'],
    'inner-focus': ['flinch'], 'steadfast': ['flinch'], 'stench': [('flinch', 5)],
    'levitate': ['ground'], 'arena-trap': ['ground'],
}


def ability_how(aid, ident, first):
    """[[desde, hasta, texto]]: cómo funciona en cada tramo de generaciones (desde la 3)."""
    out = []
    for g in range(max(3, first), MAX_GEN + 1):
        es = ABILITY_HOW_FIX.get(ident, {}).get(g)
        if es is None:
            en = SD_AB[g][str(aid)]['desc']
            tr = AB_MECH_ES.get(hashlib.sha1(en.encode()).hexdigest()[:12])
            if tr is None or tr['en'] != en:
                raise SystemExit(f'Sin traducir (tools/ability_mechanics_es.json): {ident} gen {g}: {en}')
            es = tr['es']
        if out and out[-1][2] == es and out[-1][1] == g - 1:
            out[-1][1] = g
        else:
            out.append([g, g, es])
    return out


out_abilities = {}
for a, r in sorted(abilities.items()):
    if r['is_main_series'] != '1' or int(r['generation_id']) > MAX_GEN:
        continue
    e = {'n': ability_es[a], 'g': int(r['generation_id']), 'k': r['identifier'],
         'd': ABILITY_DESC_GEN5.get(r['identifier'], ability_desc[a])}
    if r['identifier'] in ABILITY_NOTES:
        e['notes'] = ABILITY_NOTES[r['identifier']]
    e['how'] = ability_how(a, r['identifier'], int(r['generation_id']))
    if r['identifier'] in ABILITY_FIELD:
        e['field'] = [list(x) for x in ABILITY_FIELD[r['identifier']]]
    if r['identifier'] in ABILITY_MECH:
        # {concepto: desde qué generación} (Hedor hace retroceder desde la 5).
        e['mk'] = {(k if isinstance(k, str) else k[0]): (max(3, int(r['generation_id'])) if isinstance(k, str) else k[1])
                   for k in ABILITY_MECH[r['identifier']]}
    out_abilities[str(a)] = e
# CURADO (0.8.0, para filtrar las habilidades por lo que hacen): qué hace cada una,
# en grupos, y desde qué generación si no es desde que existe (Bulbapedia;
# Pararrayos y Colector dan inmunidad y suben el At. Esp. desde la Gen 5;
# antes solo atraían los ataques en los dobles; Hedor hace retroceder desde la
# Gen 5, antes solo tenía efecto fuera de combate, como Iluminación, Fuga y
# Recogemiel ahora). Claves: las de AbilityEffect en model/AbilityQuery.kt.
ABILITY_EFFECTS = {
    'stench': [('status_cause', 5)], 'drizzle': ['weather_set', 'on_entry'],
    'speed-boost': ['stats', 'speed', 'end_turn'], 'battle-armor': ['crit'], 'sturdy': ['defense'],
    'damp': ['block'], 'limber': ['status_guard'], 'sand-veil': ['accuracy', 'weather_use'],
    'static': ['status_cause', 'on_contact'], 'volt-absorb': ['immune', 'heal', 'on_hit'],
    'water-absorb': ['immune', 'heal', 'on_hit'], 'oblivious': ['status_guard'], 'cloud-nine': ['weather_block'],
    'compound-eyes': ['accuracy'], 'insomnia': ['status_guard'], 'color-change': ['form', 'on_hit'],
    'immunity': ['status_guard'], 'flash-fire': ['immune', 'offense', 'on_hit'], 'shield-dust': ['block'],
    'own-tempo': ['status_guard'], 'suction-cups': ['block'], 'intimidate': ['stats', 'on_entry'],
    'shadow-tag': ['trap'], 'rough-skin': ['damage', 'on_contact'], 'wonder-guard': ['immune', 'defense'],
    'levitate': ['immune'], 'effect-spore': ['status_cause', 'on_contact'], 'synchronize': ['status_cause'],
    'clear-body': ['stat_guard'], 'natural-cure': ['status_guard', 'on_switch'],
    'lightning-rod': ['doubles', ('immune', 5), ('stats', 5), ('on_hit', 5)], 'serene-grace': ['offense'],
    'swift-swim': ['speed', 'weather_use'], 'chlorophyll': ['speed', 'weather_use'], 'trace': ['form', 'on_entry'],
    'huge-power': ['offense'], 'poison-point': ['status_cause', 'on_contact'], 'inner-focus': ['status_guard'],
    'magma-armor': ['status_guard'], 'water-veil': ['status_guard'], 'magnet-pull': ['trap'],
    'soundproof': ['block'], 'rain-dish': ['heal', 'weather_use', 'end_turn'],
    'sand-stream': ['weather_set', 'on_entry'], 'pressure': ['on_hit'], 'thick-fat': ['defense'],
    'early-bird': ['status_guard'], 'flame-body': ['status_cause', 'on_contact'], 'keen-eye': ['stat_guard', 'accuracy'],
    'hyper-cutter': ['stat_guard'], 'pickup': ['items'], 'truant': ['drawback'], 'hustle': ['offense', 'accuracy'],
    'cute-charm': ['status_cause', 'on_contact'], 'plus': ['offense', 'doubles'], 'minus': ['offense', 'doubles'],
    'forecast': ['form', 'weather_use'], 'sticky-hold': ['items'], 'shed-skin': ['status_guard', 'end_turn'],
    'guts': ['offense', 'status_use'], 'marvel-scale': ['defense', 'status_use'], 'liquid-ooze': ['damage'],
    'overgrow': ['offense', 'low_hp'], 'blaze': ['offense', 'low_hp'], 'torrent': ['offense', 'low_hp'],
    'swarm': ['offense', 'low_hp'], 'rock-head': ['defense'], 'drought': ['weather_set', 'on_entry'],
    'arena-trap': ['trap'], 'vital-spirit': ['status_guard'], 'white-smoke': ['stat_guard'], 'pure-power': ['offense'],
    'shell-armor': ['crit'], 'air-lock': ['weather_block'], 'tangled-feet': ['accuracy'],
    'motor-drive': ['immune', 'stats', 'speed', 'on_hit'], 'rivalry': ['offense'],
    'steadfast': ['stats', 'speed', 'on_hit'], 'snow-cloak': ['accuracy', 'weather_use'], 'gluttony': ['items', 'low_hp'],
    'anger-point': ['stats', 'crit', 'on_hit'], 'unburden': ['speed', 'items'], 'heatproof': ['defense'],
    'simple': ['stats'], 'dry-skin': ['immune', 'heal', 'weather_use', 'end_turn'], 'download': ['stats', 'on_entry'],
    'iron-fist': ['offense'], 'poison-heal': ['heal', 'status_use', 'end_turn'], 'adaptability': ['offense'],
    'skill-link': ['offense'], 'hydration': ['status_guard', 'weather_use', 'end_turn'],
    'solar-power': ['offense', 'weather_use', 'drawback', 'end_turn'], 'quick-feet': ['speed', 'status_use'],
    'normalize': ['drawback'], 'sniper': ['offense', 'crit'], 'magic-guard': ['defense'], 'no-guard': ['accuracy'],
    'stall': ['speed', 'drawback'], 'technician': ['offense'], 'leaf-guard': ['status_guard', 'weather_use'],
    'klutz': ['items', 'drawback'], 'mold-breaker': ['bypass', 'on_entry'], 'super-luck': ['crit'],
    'aftermath': ['damage'], 'anticipation': ['info', 'on_entry'], 'forewarn': ['info', 'on_entry'],
    'unaware': ['bypass'], 'tinted-lens': ['offense'], 'filter': ['defense'], 'slow-start': ['drawback', 'on_entry'],
    'scrappy': ['bypass'], 'storm-drain': ['doubles', ('immune', 5), ('stats', 5), ('on_hit', 5)],
    'ice-body': ['heal', 'weather_use', 'end_turn'], 'solid-rock': ['defense'], 'snow-warning': ['weather_set', 'on_entry'],
    'honey-gather': ['items'], 'frisk': ['info', 'items', 'on_entry'], 'reckless': ['offense'], 'multitype': ['form'],
    'flower-gift': ['form', 'weather_use', 'doubles'], 'bad-dreams': ['damage', 'end_turn'],
    'pickpocket': ['items', 'on_contact'], 'sheer-force': ['offense'], 'contrary': ['stats'],
    'unnerve': ['items', 'on_entry'], 'defiant': ['stats', 'on_hit'], 'defeatist': ['drawback', 'low_hp'],
    'cursed-body': ['block', 'on_hit'], 'healer': ['status_guard', 'doubles', 'end_turn'],
    'friend-guard': ['defense', 'doubles'], 'weak-armor': ['stats', 'speed', 'on_hit'], 'multiscale': ['defense'],
    'toxic-boost': ['offense', 'status_use'], 'flare-boost': ['offense', 'status_use'], 'harvest': ['items', 'end_turn'],
    'telepathy': ['block', 'doubles'], 'moody': ['stats', 'end_turn'], 'overcoat': ['weather_block'],
    'poison-touch': ['status_cause', 'on_contact'], 'regenerator': ['heal', 'on_switch'], 'big-pecks': ['stat_guard'],
    'sand-rush': ['speed', 'weather_use'], 'wonder-skin': ['block'], 'analytic': ['offense'],
    'illusion': ['form', 'on_entry'], 'imposter': ['form', 'on_entry'], 'infiltrator': ['bypass'],
    'mummy': ['form', 'on_contact'], 'moxie': ['stats'], 'justified': ['stats', 'on_hit'],
    'rattled': ['stats', 'speed', 'on_hit'], 'magic-bounce': ['block'], 'sap-sipper': ['immune', 'stats', 'on_hit'],
    'prankster': ['speed'], 'sand-force': ['offense', 'weather_use'], 'iron-barbs': ['damage', 'on_contact'],
    'zen-mode': ['form', 'low_hp'], 'victory-star': ['accuracy', 'doubles'], 'turboblaze': ['bypass', 'on_entry'],
    'teravolt': ['bypass', 'on_entry'],
    # Sin efecto en combate en estas generaciones: Iluminación, Fuga, y Metal Pesado y Liviano solo cambian el peso.
    'illuminate': [], 'run-away': [], 'heavy-metal': [], 'light-metal': [],
}
ABILITY_EFFECT_KEYS = {
    'offense', 'defense', 'immune', 'status_guard', 'status_cause', 'status_use', 'stats', 'stat_guard', 'accuracy',
    'speed', 'heal', 'damage', 'crit', 'bypass', 'trap', 'items', 'info', 'block', 'form', 'drawback',
    'weather_set', 'weather_use', 'weather_block', 'on_entry', 'on_contact', 'on_hit', 'end_turn', 'on_switch',
    'low_hp', 'doubles',
}
for _ident, _tags in ABILITY_EFFECTS.items():
    assert all((t if isinstance(t, str) else t[0]) in ABILITY_EFFECT_KEYS for t in _tags), _ident
for _a in out_abilities.values():
    _tags = ABILITY_EFFECTS[_a['k']]  # todas las habilidades, sin olvidar ninguna
    if _tags:
        _a['ef'] = {(t if isinstance(t, str) else t[0]): max(_a['g'], 0 if isinstance(t, str) else t[1]) for t in _tags}

for ident in list(DESC_GEN5) + list(ABILITY_DESC_GEN5) + list(ABILITY_NOTES):
    assert ident in {m['k'] for m in out_moves} or ident in {e['k'] for e in out_abilities.values()}, ident

# ================================================================= qué aprende cada uno
# learnsets.txt, una línea por Pokémon, juego y forma de aprender:
#   <id del Pokémon> <juego> <forma> <movimientos>
# formas: L nivel ("nivel:movimiento", en el orden del juego), M MT/MO, E huevo,
# B huevo con la Bola Luminosa (Placaje Eléctrico de Pichu), T tutor,
# F al cambiar de forma (Rotom).
LEARN_METHOD = {1: 'L', 4: 'M', 2: 'E', 6: 'B', 3: 'T', 10: 'F'}
learn = defaultdict(lambda: defaultdict(list))
for r in rd('pokemon_moves'):
    vg = int(r['version_group_id'])
    meth = LEARN_METHOD.get(int(r['pokemon_move_method_id']))
    mid = int(r['move_id'])
    if vg not in VGS or meth is None or mid > MAX_MOVE:
        continue
    learn[(int(r['pokemon_id']), vg)][meth].append((int(r['level'] or 0), int(r['order'] or 0), mid))


# ================================================================= movimientos en Blanco
# CURADO: dónde y cuándo se consigue cada MT/MO y cada tutor en Blanco, con su
# momento de la aventura (el orden de LOC; lo que te dan al ganar un gimnasio,
# justo después de su medalla: 51, 81, 101, 151, 191, 231, 251, 285; ciudades
# sin Pokémon salvajes: Ciudad Mayólica 135, Ciudad Loza 215, Puente Axial 277,
# Ciudad Caolín 282). Fuentes: PokémonDB y la guía de Smogon (BW TMs), con
# Bulbapedia para lo dudoso (Terremoto y Comesueños, tras la Liga; Bola Sombra,
# en la vuelta de la historia al Castillo Ancestral; la Profesora Encina:
# Bulbapedia dice 25/60/115 vistos y Serebii 30/60/100, así que va con las dos
# cifras y, para las medallas, al final de la historia). Nombres: WikiDex.
P, T = PRE, POST
MARTS = {'mayolica': 'Ciudad Mayólica, en la tienda', 'loza': 'Ciudad Loza, en la tienda',
         'teja': 'Ciudad Teja, en la tienda', 'r9': 'Centro Comercial R9 (Ruta 9)'}
METRO = 'Estación Radial del Metro Batalla (Ciudad Mayólica)'
WHITE_TM = {
    'MT01': ('Almacenes Frigoríficos: un sabio, tras la Liga', T, 600),
    'MT02': ('Calle Victoria', P, 300),
    'MT03': ('Boquete Gigante', T, 600),
    'MT04': ('Castillo Ancestral: un sabio, tras la Liga', T, 600),
    'MT05': ('Ruta 10', P, 290),
    'MT06': ('Ruta 17 (con Surf)', P, 242),
    'MT07': (MARTS['loza'] + ' (50.000 ₽)', P, 215),
    'MT08': ('Ruta 14: un sabio, tras la Liga', T, 600),
    'MT09': ('Ruta 15 (con Fuerza)', T, 600),
    'MT10': ('Pueblo Arcilla: la Profesora Encina, al haber visto 100-115 Pokémon de Teselia (las guías no coinciden)', P, 310),
    'MT11': (MARTS['loza'] + ' (50.000 ₽)', P, 215),
    'MT12': ('Calle Victoria', P, 300),
    'MT13': ('Boquete Gigante', T, 600),
    'MT14': (MARTS['teja'] + ' (70.000 ₽)', P, 250),
    'MT15': (MARTS['r9'] + ' (90.000 ₽)', P, 280),
    'MT16': (MARTS['mayolica'] + ' (30.000 ₽)', P, 135),
    'MT17': ('Pueblo Arcilla: la Profesora Encina, al haber visto 60 Pokémon de Teselia', P, 310),
    'MT18': (MARTS['loza'] + ' (50.000 ₽)', P, 215),
    'MT19': ('Ruta 18', P, 243),
    'MT20': (MARTS['mayolica'] + ' (30.000 ₽)', P, 135),
    'MT21': (MARTS['mayolica'] + ' (10.000 ₽)', P, 135),
    'MT22': ('Bosque Azulejo', P, 90),
    'MT23': (METRO + ', 36 PB', P, 135),
    'MT24': ('Laboratorio P+P (con Surf)', P, 244),
    'MT25': (MARTS['teja'] + ' (70.000 ₽)', P, 250),
    'MT26': ('Castillo Ancestral, al fondo del laberinto: tras la Liga', T, 600),
    'MT27': (MARTS['mayolica'] + ' (10.000 ₽)', P, 135),
    'MT28': ('Ruta 4: un obrero, en la casa de descanso del norte', P, 110),
    'MT29': ('Ruta 13 (con Fuerza)', T, 600),
    'MT30': ('Castillo Ancestral, abajo: al volver en la historia, antes de la 8.ª medalla', P, 262),
    'MT31': ('Ciudad Teja: una señora, en el Centro Pokémon', P, 250),
    'MT32': ('Ruta 18: un sabio, tras la Liga', T, 600),
    'MT33': (MARTS['mayolica'] + ' (30.000 ₽)', P, 135),
    'MT34': (METRO + ', 48 PB', P, 135),
    'MT35': ('Santuario Abundancia', T, 600),
    'MT36': ('Ruta 8', P, 270),
    'MT37': (MARTS['loza'] + ' (50.000 ₽)', P, 215),
    'MT38': (MARTS['teja'] + ' (70.000 ₽)', P, 250),
    'MT39': ('Zona Desierto', P, 120),
    'MT40': ('Ciudad Loza: en la pista, tras ganar el gimnasio', P, 231),
    'MT41': ('Ruta 4', P, 110),
    'MT42': ('Ruta 8: una dama', P, 270),
    'MT43': ('Puente Axial: una chica', P, 277),
    'MT44': ('Ciudad Porcelana: un montañero, en un edificio', P, 100),
    'MT45': ('Ciudad Porcelana: una chica, en un edificio', P, 100),
    'MT46': ('Cueva Manantial', P, 70),
    'MT47': ('Cueva Manantial, abajo (con Surf)', P, 241),
    'MT48': (METRO + ', 36 PB', P, 135),
    'MT49': ('Ciudad Mayólica: una dama, en el Musical', P, 135),
    'MT50': ('Ruta 11 (con Cascada)', T, 600),
    'MT51': (METRO + ', 48 PB', P, 135),
    'MT52': ('Cueva Manantial, abajo (con Surf)', P, 241),
    'MT53': ('Ruta 12', T, 600),
    'MT54': ('Pueblo Arcilla: la Profesora Encina, al haber visto 25-30 Pokémon de Teselia (las guías no coinciden)', P, 310),
    'MT55': ('Almacenes Frigoríficos', P, 190),
    'MT56': ('Ruta 9: al salir del Puente Axial', P, 279),
    'MT57': ('Ruta 7: una chica', P, 220),
    'MT58': ('Ciudad Loza, en la zona de carga', P, 215),
    'MT59': (METRO + ', 48 PB', P, 135),
    'MT60': (METRO + ', 48 PB', P, 135),
    'MT61': ('Torre de los Cielos', P, 230),
    'MT62': ('Gimnasio de Ciudad Loza, al ganarlo', P, 231),
    'MT63': ('Torre Duodraco, por fuera (con Surf)', P, 260),
    'MT64': (METRO + ', 48 PB', P, 135),
    'MT65': ('Torre de los Cielos', P, 230),
    'MT66': ('Ruta 16 (con Fuerza)', P, 140),
    'MT67': ('Gimnasio de Ciudad Esmalte, al ganarlo', P, 81),
    'MT68': (MARTS['r9'] + ' (90.000 ₽)', P, 280),
    'MT69': ('Cueva Electrorroca: un sabio, tras la Liga', T, 600),
    'MT70': ('Ciudad Porcelana: un hombre, en un callejón', P, 100),
    'MT71': ('Gruta Superación', T, 600),
    'MT72': ('Gimnasio de Ciudad Mayólica, al ganarlo', P, 151),
    'MT73': (MARTS['mayolica'] + ' (10.000 ₽)', P, 135),
    'MT74': (MARTS['mayolica'] + ' (10.000 ₽)', P, 135),
    'MT75': ('Solar de los Sueños: un sabio, tras la Liga', T, 600),
    'MT76': ('Gimnasio de Ciudad Porcelana, al ganarlo', P, 101),
    'MT77': (METRO + ', 48 PB', P, 135),
    'MT78': ('Gimnasio de Ciudad Fayenza, al ganarlo', P, 191),
    'MT79': ('Gimnasio de Ciudad Teja, al ganarlo', P, 251),
    'MT80': ('Cueva Loza (con Surf y Fuerza)', P, 245),
    'MT81': ('Ruta 7', P, 220),
    'MT82': ('Gimnasio de Ciudad Caolín, al ganarlo', P, 285),
    'MT83': ('Gimnasio de Ciudad Gres, al ganarlo', P, 51),
    'MT84': ('Ruta 6 (con Surf)', P, 241),
    'MT85': ('Solar de los Sueños, en el sótano: tras la Liga', T, 600),
    'MT86': ('Bosque Azulejo', P, 90),
    'MT87': (METRO + ', 36 PB', P, 135),
    'MT88': (METRO + ', 36 PB', P, 135),
    'MT89': ('Ruta 13: una chica, a cambio de tres objetos de la ruta', T, 600),
    'MT90': ('Monte Tuerca, solo en invierno', P, 240),
    'MT91': ('Monte Tuerca', P, 240),
    'MT92': ('Santuario Abundancia (con Surf)', T, 600),
    'MT93': ('Calle Victoria', P, 300),
    'MT94': ('Bosque Azulejo: una chica, a la entrada', P, 90),
    'MT95': ('Ciudad Porcelana: hace falta la Cápsula Candado, que en Blanco no se puede conseguir', NONE, None),
    'MO01': ('Ciudad Gres, tras ganar el gimnasio', P, 51),
    'MO02': ('Ciudad Fayenza, tras ganar el gimnasio (un combate al salir)', P, 191),
    'MO03': ('Monte Tuerca, a la entrada', P, 240),
    'MO04': ('Ciudad Mayólica: en una casa', P, 135),
    'MO05': ('Ruta 18', P, 243),
    'MO06': ('Pueblo Arenisca', T, 600),
}
WHITE_TUTOR = {
    'grass-pledge': ('Ciudad Fayenza: a los iniciales', P, 180),
    'fire-pledge': ('Ciudad Fayenza: a los iniciales', P, 180),
    'water-pledge': ('Ciudad Fayenza: a los iniciales', P, 180),
    'frenzy-plant': ('Ruta 13: a los iniciales del todo evolucionados', T, 600),
    'blast-burn': ('Ruta 13: a los iniciales del todo evolucionados', T, 600),
    'hydro-cannon': ('Ruta 13: a los iniciales del todo evolucionados', T, 600),
    'draco-meteor': ('Ciudad Caolín: a los de tipo Dragón', P, 285),
    'relic-song': ('Ciudad Porcelana: solo a Meloetta', P, 100),
    'secret-sword': ('Pantano Teja: solo a Keldeo', P, 275),
}


def white_move_sources():
    """Por movimiento: cómo se consigue la MT/MO o el tutor en Blanco."""
    out = defaultdict(list)
    move_by_ident = {r['identifier']: mid for mid, r in move_rows.items()}
    seen = set()
    for mid, labels in machine_of.items():
        label = labels.get('11')
        if not label:
            continue
        where, ph, od = WHITE_TM[label]
        out[str(mid)].append({'k': label, 'w': where, 'ph': ph, 'ord': od})
        seen.add(label)
    assert seen == set(WHITE_TM), set(WHITE_TM) ^ seen
    for ident, (where, ph, od) in WHITE_TUTOR.items():
        out[str(move_by_ident[ident])].append({'k': 'tutor', 'w': where, 'ph': ph, 'ord': od})
    return dict(out)



# ================================================================= movimientos en Perla
# CURADO: dónde y cuándo se consigue cada MT/MO y cada tutor en Diamante/Perla,
# en el orden de PEARL_LOC (lo de ganar un gimnasio, justo después de su
# medalla: 51, 81, 101, 151, 191, 231, 251, 285). Si hay varias formas, la
# primera es la de antes y las demás van detrás ("también..."). En la Gen 4
# cada MT se gasta al usarla (las MO no). Fuentes: la lista de Diamante y Perla
# de pokemondb/dittobase (la de Bulbapedia; Serebii tiene errores viejos, p. ej.
# la MT42), con los requisitos de MO de altissimo1 y el recorrido de Bulbapedia
# (la MT01, en el sótano de la Puerta Pirita, con Fuerza y Surf). Precios:
# Centro Comercial (₽), Casino (fichas) y Parque Batalla (PB, tras la historia).
# Cuando no está claro cuándo se llega a la del suelo (MT24 del Valle Eólico,
# MT38 del Lago Veraz), cuenta la de la tienda o el casino.
CC = 'Centro Comercial de Ciudad Rocavelo'
CAS = 'Casino de Ciudad Rocavelo'
PB = 'Parque Batalla'
SHARDS = 'Ruta 212: el coleccionista de la casa, a cambio de 10 {} (del Subsuelo)'
PEARL_TM = {
    'MT01': ('Puerta Pirita, en el sótano (con Golpe Roca, Fuerza y Surf)', P, 231),
    'MT02': ('Monte Corona, en las cuevas altas (con Treparrocas)', P, 256),
    'MT03': ('Senda Desolada (con Surf y Golpe Roca)', P, 191),
    'MT04': (PB + ' (48 PB)', T, 600),
    'MT05': ('Ruta 213 (con Treparrocas)', P, 251),
    'MT06': ('Ruta 212, en el pantano; también en el ' + PB + ' (32 PB)', P, 155),
    'MT07': (SHARDS.format('Partes Verdes') + '; también en la Ruta 217', P, 155),
    'MT08': (PB + ' (48 PB)', T, 600),
    'MT09': ('Ruta 204, al norte', P, 55),
    'MT10': ('Ciudad Jubileo: en la Escuela de Entrenadores, tras vencer a los alumnos; también en el '
             + CAS + ' (6.000 fichas)', P, 18),
    'MT11': ('Ruta 212, al norte (con Corte o Surf); también a cambio de 10 Partes Rojas', P, 158),
    'MT12': ('Ruta 211, al oeste, bajo el puente (con Golpe Roca)', P, 74),
    'MT13': (CAS + ' (10.000 fichas); también en la Ruta 216', P, 99),
    'MT14': (CC + ' (5.500 ₽); también en el Lago Agudeza', P, 99),
    'MT15': (CC + ' (7.500 ₽)', P, 99),
    'MT16': (CC + ' (2.000 ₽)', P, 99),
    'MT17': (CC + ' (2.000 ₽)', P, 99),
    'MT18': (SHARDS.format('Partes Azules') + '; también en la Ruta 223', P, 155),
    'MT19': ('Ruta 209 (con Surf)', P, 191),
    'MT20': (CC + ' (2.000 ₽)', P, 99),
    'MT21': (CAS + ' (8.000 fichas); también en el almacén del Equipo Galaxia', P, 99),
    'MT22': (CC + ' (3.000 ₽)', P, 99),
    'MT23': ('Isla Hierro, en el sótano', P, 225),
    'MT24': (CAS + ' (10.000 fichas); también en el Valle Eólico', P, 99),
    'MT25': (CC + ' (5.500 ₽); también en el Lago Valor', P, 99),
    'MT26': ('Cueva Extravío, en la zona secreta bajo el camino de bicis (con Corte, Fuerza y bici); '
             'también en el ' + PB + ' (80 PB)', P, 232),
    'MT27': ('Torre Perdida; también en el ' + CAS + ' (8.000 fichas)', P, 94),
    'MT28': ('Túnel del Ruinamaníaco (Ruta 214)', P, 106),
    'MT29': (CAS + ' (10.000 fichas); también en la Ruta 211, al este (con Golpe Roca y Treparrocas)', P, 99),
    'MT30': ('Ruta 210, al norte (con Golpe Roca y bici)', P, 165),
    'MT31': ('Puerta Pirita, en el sótano (con Golpe Roca y Surf); también en el ' + PB + ' (40 PB)', P, 191),
    'MT32': ('Cueva Extravío (con Corte y Golpe Roca); también en el ' + CAS + ' (4.000 fichas)', P, 85),
    'MT33': (CC + ' (2.000 ₽)', P, 99),
    'MT34': ('Ruta 215', P, 98),
    'MT35': (CAS + ' (10.000 fichas); también en la Forja Fuego', P, 99),
    'MT36': ('Almacén del Equipo Galaxia, en el sótano; también en el ' + PB + ' (80 PB)', P, 254),
    'MT37': (SHARDS.format('Partes Amarillas') + '; también en la Ruta 228', P, 155),
    'MT38': (CC + ' (5.500 ₽); también en el Lago Veraz', P, 99),
    'MT39': ('Senda Desolada (con Golpe Roca)', P, 55),
    'MT40': ('Ruta 213 (con Golpe Roca); también en el ' + PB + ' (40 PB)', P, 115),
    'MT41': ('Calle Victoria (con Treparrocas)', P, 300),
    'MT42': ('Zona Sobrevivir: un hombre, en la casa del sur', T, 600),
    'MT43': ('Plaza Amistad (Ciudad Corazón)', P, 91),
    'MT44': (CAS + ' (6.000 fichas)', P, 99),
    'MT45': ('Plaza Amistad (Ciudad Corazón); también en el ' + PB + ' (32 PB)', P, 91),
    'MT46': ('Ciudad Vetusta (con Corte)', P, 81),
    'MT47': ('Ruta 209 (con Corte)', P, 92),
    'MT48': ('Ciudad Canal: una chica, en una casa', P, 215),
    'MT49': ('Almacén del Equipo Galaxia', P, 254),
    'MT50': ('Montaña Dura', T, 600),
    'MT51': ('Ruta 210, al sur: una chica', P, 97),
    'MT52': (CC + ' (5.500 ₽)', P, 99),
    'MT53': ('Ruta 226; también en el ' + PB + ' (64 PB)', T, 600),
    'MT54': (CC + ' (2.000 ₽)', P, 99),
    'MT55': ('Gimnasio de Ciudad Pradera, al ganarlo', P, 151),
    'MT56': ('Ruta 222: un entrenador', P, 270),
    'MT57': ('Gimnasio de Ciudad Marina, al ganarlo', P, 285),
    'MT58': (CAS + ' (2.000 fichas)', P, 99),
    'MT59': ('Calle Victoria; también en el ' + PB + ' (80 PB)', P, 300),
    'MT60': ('Gimnasio de Ciudad Rocavelo, al ganarlo', P, 101),
    'MT61': (PB + ' (32 PB)', T, 600),
    'MT62': ('Ruta 212, al sur (con bici)', P, 155),
    'MT63': ('Ciudad Rocavelo: un entrenador', P, 99),
    'MT64': (CAS + ': tras 10 rondas extra seguidas', P, 99),
    'MT65': ('Gimnasio de Ciudad Corazón, al ganarlo', P, 191),
    'MT66': ('Ruta 215: un entrenador', P, 98),
    'MT67': ('Ciudad Vetusta: una señora, en el bloque de viviendas', P, 72),
    'MT68': (CAS + ' (20.000 fichas)', P, 99),
    'MT69': ('Monte Corona, entrando por la Ruta 211', P, 76),
    'MT70': ('Puerta Pirita, en el sótano (con Golpe Roca); también en el ' + CC + ' (1.000 ₽)', P, 52),
    'MT71': ('Calle Victoria; también en el ' + PB + ' (80 PB)', P, 300),
    'MT72': ('Gimnasio de Ciudad Puntaneva, al ganarlo', P, 251),
    'MT73': (PB + ' (32 PB)', T, 600),
    'MT74': (CAS + ' (15.000 fichas)', P, 99),
    'MT75': (CAS + ' (4.000 fichas)', P, 99),
    'MT76': ('Gimnasio de Ciudad Pirita, al ganarlo', P, 51),
    'MT77': ('Ruta 211, al este: un entrenador', P, 172),
    'MT78': ('Ruta 204, al norte: una señora al final del camino (con Corte)', P, 81),
    'MT79': ('Calle Victoria (con Fuerza y Treparrocas)', P, 300),
    'MT80': ('Monte Corona (con Surf y Treparrocas)', P, 256),
    'MT81': ('Ruta 221; también en el ' + PB + ' (64 PB)', P, 205),
    'MT82': ('Bosque Vetusto (con Corte)', P, 81),
    'MT83': (CC + ' (2.000 ₽)', P, 99),
    'MT84': ('Ruta 212, al sur (con Surf)', P, 191),
    'MT85': ('Orilla Valor (con Treparrocas)', P, 251),
    'MT86': ('Gimnasio de Ciudad Vetusta, al ganarlo', P, 81),
    'MT87': ('Mansión Pokémon (Ruta 212): en el despacho del dueño', P, 158),
    'MT88': ('Pueblo Aromaflor: una chica, en una casa', P, 58),
    'MT89': (CAS + ' (6.000 fichas); también en Ciudad Canal (con Surf)', P, 99),
    'MT90': ('Vieja Mansión (con Corte); también en el ' + CAS + ' (2.000 fichas)', P, 82),
    'MT91': ('Gimnasio de Ciudad Canal, al ganarlo', P, 231),
    'MT92': ('Hotel Gran Lago (Orilla Valor): un payaso', P, 110),
    'MO01': ('Ciudad Vetusta: te la da Cintia tras ganar el gimnasio', P, 81),
    'MO02': ('Ciudad Rocavelo: a la entrada del almacén del Equipo Galaxia, tras ganar el gimnasio', P, 101),
    'MO03': ('Pueblo Caelestis: te la da la abuela de Cintia', P, 170),
    'MO04': ('Torre Perdida, en lo más alto', P, 94),
    'MO05': ('Gran Pantano: un hombre', P, 125),
    'MO06': ('Puerta Pirita: un montañero', P, 26),
    'MO07': ('Ciudad Marina: te la da Yasmina tras ganar el gimnasio', P, 285),
    'MO08': ('Ruta 217', P, 244),
}
PEARL_TUTOR = {
    'draco-meteor': ('Ruta 210, al norte: la abuela de la casa (con Treparrocas), a los de tipo Dragón con la '
                     'amistad al máximo', P, 252),
    'frenzy-plant': ('Ruta 228: a los iniciales del todo evolucionados con la amistad al máximo', T, 600),
    'blast-burn': ('Ruta 228: a los iniciales del todo evolucionados con la amistad al máximo', T, 600),
    'hydro-cannon': ('Ruta 228: a los iniciales del todo evolucionados con la amistad al máximo', T, 600),
}


def move_sources(vg, tms, tutors):
    """Por movimiento: cómo se consigue la MT/MO o el tutor en un juego."""
    out = defaultdict(list)
    move_by_ident = {r['identifier']: mid for mid, r in move_rows.items()}
    seen = set()
    for mid, labels in machine_of.items():
        label = labels.get(str(vg))
        if not label:
            continue
        where, ph, od = tms[label]
        out[str(mid)].append({'k': label, 'w': where, 'ph': ph, 'ord': od})
        seen.add(label)
    assert seen == set(tms), set(tms) ^ seen
    for ident, (where, ph, od) in tutors.items():
        out[str(move_by_ident[ident])].append({'k': 'tutor', 'w': where, 'ph': ph, 'ord': od})
    # Los tutores del juego son justo los del curado (los que se aprenden "por tutor" en sus datos).
    taught = {mid for (pid, v), per in learn.items() if v == vg for _, _, mid in per.get('T', [])}
    assert taught == {move_by_ident[i] for i in tutors}, taught ^ {move_by_ident[i] for i in tutors}
    return dict(out)


# ================================================================= salida
used_abilities = set()
out_pokemon = []
for pid in entries:
    p = pokemon[pid]
    sid = int(p['species_id'])
    s = species[sid]
    sgen = int(s['generation_id'])
    if pid in FORM_GEN:
        fgen, battle_only, fid, fkey = FORM_GEN[pid]
    else:
        fgen, battle_only, fid, fkey = sgen, False, DEFAULT_FORM[pid], None
    first = max(sgen, fgen)
    e = {
        'id': pid, 'sp': sid,
        'n': species_es[sid]['name'],
        'g': first,
        'ge': species_es[sid]['genus'],
        'h': int(p['height']), 'w': int(p['weight']),
    }
    if fkey:
        e['fk'] = fkey
        e['f'] = form_es.get(fid, {}).get('form_name') or fkey
    if battle_only:
        e['bo'] = True
    var = []
    for g in range(first, MAX_GEN + 1):
        v = {'t': types_in(pid, g), 's': stats_in(pid, g)}
        ab = abilities_in(pid, g)
        ab = fix_abilities(p['identifier'], g, ab)
        v['s'] = fix_stats(p['identifier'], g, v['s'])
        if ab:
            v['a'] = [[a, 1 if hidden else 0] for a, hidden in ab]
            used_abilities.update(a for a, _ in ab)
        ev = evs_in(pid, g)
        if ev:
            v['ev'] = ev
        if var and var[-1]['v'] == v:
            var[-1]['g'][1] = g
        else:
            var.append({'g': [g, g], 'v': v})
    e['var'] = [dict(g=x['g'], **x['v']) for x in var]
    if pid == sid or p['is_default'] == '1':
        e['dx'] = dex_numbers.get(sid, {})
        e['eg'] = egg_of[sid]
        e['gr'] = int(s['gender_rate'])
        e['cr'] = int(s['capture_rate'])
        e['bh'] = int(s['base_happiness'])
        e['hc'] = int(s['hatch_counter'])
        e['grw'] = growth[int(s['growth_rate_id'])]
        e['col'] = colors[int(s['color_id'])]
        e['ch'] = int(s['evolution_chain_id'])
        if pre_of.get(sid):
            e['pre'] = pre_of[sid]
            e['evo'] = evolutions_of(sid)
        if s['is_baby'] == '1':
            e['baby'] = True
        if s['is_legendary'] == '1':
            e['leg'] = True
        if s['is_mythical'] == '1':
            e['myth'] = True
        e['av'] = {'white': game_entry(white, sid)}
        if sid in pearl:
            e['av']['pearl'] = game_entry(pearl, sid)
    else:
        e['base'] = sid
    out_pokemon.append(e)

# Formas: la disponibilidad de la especie, salvo las que en Blanco no se pueden conseguir.
FORMS_NOT_IN_WHITE = {'tornadus-therian', 'thundurus-therian', 'landorus-therian', 'kyurem-black',
                      'kyurem-white', 'keldeo-resolute', 'castform-sunny', 'castform-rainy', 'castform-snowy',
                      'deoxys-attack', 'deoxys-defense', 'deoxys-speed', 'wormadam-sandy', 'wormadam-trash',
                      'giratina-origin', 'shaymin-sky', 'meloetta-pirouette'}
FORMS_NOT_IN_PEARL = {'deoxys-attack', 'deoxys-defense', 'deoxys-speed', 'giratina-origin', 'shaymin-sky',
                      'rotom-heat', 'rotom-wash', 'rotom-frost', 'rotom-fan', 'rotom-mow'}
by_id = {e['id']: e for e in out_pokemon}
for e in out_pokemon:
    if 'base' in e:
        ident = pokemon[e['id']]['identifier']
        base = by_id[e['sp']]['av']['white']
        if ident in FORMS_NOT_IN_WHITE:
            e['av'] = {'white': {'ph': NONE if base['ph'] == NONE or 'therian' in ident or 'kyurem-' in ident
                                 or 'keldeo' in ident else base['ph']}}
        elif ident == 'basculin-blue-striped':
            recs = [r for pid2, r in encounter_records(18) if pid2 == e['id']]
            fake = {'ph': PRE if any(not r['post'] for r in recs) else POST, 'how': recs,
                    'lv': min(r['lv'][0] for r in recs), 'ord': min(r['ord'] for r in recs), 'via': []}
            e['av'] = {'white': game_entry({e['sp']: fake}, e['sp'])}
        else:
            e['av'] = {'white': {'ph': base['ph']}}
        if ident.startswith('rotom-') and e['av']['white']['ph'] != NONE:
            e['av']['white']['note'] = 'Cambia de forma con las cajas del almacén del Centro Comercial (Ruta 9)'
        if ident == 'darmanitan-zen':
            e['av']['white']['note'] = ('En combate, si tiene la habilidad Modo Daruma: la tienen los Darmanitan de las '
                                        'estatuas de la Zona Desierto, que despiertan con un Caramelo Furia (uno, en '
                                        'Ciudad Teja en invierno; otro te lo da la Profesora Encina tras la historia)')
        # En Perla: las formas de la Gen 4 (las de la 5 aún no existen).
        if e['g'] <= 4 and 'pearl' in by_id[e['sp']]['av']:
            pbase = by_id[e['sp']]['av']['pearl']
            if ident in FORMS_NOT_IN_PEARL:
                e['av']['pearl'] = {'ph': NONE}
                if ident.startswith('rotom-'):
                    e['av']['pearl']['note'] = 'Las formas de Rotom llegan en Pokémon Platino'
            else:
                e['av']['pearl'] = {'ph': pbase['ph']}
            if ident.startswith('wormadam-') and pbase['ph'] != NONE:
                e['av']['pearl']['note'] = ('Evoluciona de un Burmy hembra con ese manto: Burmy lo cambia según dónde '
                                            'combatió por última vez (en cuevas o arena, el de arena; en edificios, '
                                            'el de basura)')

# ---- Objetos (0.13.0, para el build): los que existen en cada generación
# (Gen 2-5, según Showdown), su nombre en castellano (PokeAPI) y, curado, lo
# que hacen con la potencia de los ataques.

# CURADO (Bulbapedia; comprobado con el código de Showdown más abajo): por
# objeto, [desde, hasta, qué, argumento, ×100]. Qué: "type" (ataques de ese
# tipo), "gem" (el primer ataque de ese tipo; se gasta), "phys"/"spec"
# (físicos/especiales), "atk"/"spa" (el Ataque o el Ataque Especial: lo mismo
# para sus ataques físicos o especiales), "all" (todos sus ataques), "dmg"
# (el daño de todos), "se" (el daño de los superefectivos).
TYPE_ITEMS = {
    'blackbelt': 'fighting', 'blackglasses': 'dark', 'charcoal': 'fire', 'dragonfang': 'dragon',
    'hardstone': 'rock', 'magnet': 'electric', 'metalcoat': 'steel', 'miracleseed': 'grass',
    'mysticwater': 'water', 'nevermeltice': 'ice', 'poisonbarb': 'poison', 'sharpbeak': 'flying',
    'silverpowder': 'bug', 'softsand': 'ground', 'spelltag': 'ghost', 'twistedspoon': 'psychic',
    'silkscarf': 'normal',
}
ITEM_POWER = defaultdict(list)
for _i, _t in TYPE_ITEMS.items():
    if _i not in ('dragonfang', 'silkscarf'):  # en la Gen 2, el Colmillo de Dragón no hace nada (un fallo del juego)
        ITEM_POWER[_i].append([2, 2, 'type', _t, 110])
    ITEM_POWER[_i] += [[3, 3, 'type', _t, 110], [4, 5, 'type', _t, 120]]
ITEM_POWER['dragonscale'].append([2, 2, 'type', 'dragon', 110])  # en su lugar, la Escama Dragón
ITEM_POWER['pinkbow'].append([2, 2, 'type', 'normal', 110])
ITEM_POWER['polkadotbow'].append([2, 2, 'type', 'normal', 110])
ITEM_POWER['seaincense'] += [[3, 3, 'type', 'water', 105], [4, 5, 'type', 'water', 120]]
for _i, _t in {'waveincense': 'water', 'oddincense': 'psychic', 'rockincense': 'rock', 'roseincense': 'grass'}.items():
    ITEM_POWER[_i].append([4, 5, 'type', _t, 120])
for _i, _t in {'dracoplate': 'dragon', 'dreadplate': 'dark', 'earthplate': 'ground', 'fistplate': 'fighting',
               'flameplate': 'fire', 'icicleplate': 'ice', 'insectplate': 'bug', 'ironplate': 'steel',
               'meadowplate': 'grass', 'mindplate': 'psychic', 'skyplate': 'flying', 'splashplate': 'water',
               'spookyplate': 'ghost', 'stoneplate': 'rock', 'toxicplate': 'poison', 'zapplate': 'electric'}.items():
    ITEM_POWER[_i].append([4, 5, 'type', _t, 120])
for _t in TYPES:
    ITEM_POWER[_t + 'gem'].append([5, 5, 'gem', _t, 150])  # Gen 5: ×1,5 (Showdown: la condición "gem")
ITEM_POWER['choiceband'].append([3, 5, 'atk', None, 150])
ITEM_POWER['choicespecs'].append([4, 5, 'spa', None, 150])
ITEM_POWER['muscleband'].append([4, 5, 'phys', None, 110])
ITEM_POWER['wiseglasses'].append([4, 5, 'spec', None, 110])
ITEM_POWER['lifeorb'].append([4, 5, 'dmg', None, 130])
ITEM_POWER['expertbelt'].append([4, 5, 'se', None, 120])
ITEM_POWER['lightball'] += [[2, 3, 'spa', None, 200], [4, 4, 'all', None, 200], [5, 5, 'atk', None, 200], [5, 5, 'spa', None, 200]]
ITEM_POWER['thickclub'].append([2, 5, 'atk', None, 200])
ITEM_POWER['deepseatooth'].append([3, 5, 'spa', None, 200])
ITEM_POWER['souldew'].append([3, 5, 'spa', None, 150])
for _i, _ts in {'adamantorb': ('steel', 'dragon'), 'lustrousorb': ('water', 'dragon'), 'griseousorb': ('ghost', 'dragon')}.items():
    ITEM_POWER[_i] += [[4, 5, 'type', _t, 120] for _t in _ts]
# CURADO: quién tiene que llevarlo para que haga algo (número nacional).
ITEM_USERS = {'lightball': [25], 'thickclub': [104, 105], 'deepseatooth': [366], 'souldew': [380, 381],
              'adamantorb': [483], 'lustrousorb': [484], 'griseousorb': [487]}
# En la Gen 2, Showdown los hace en el cálculo de los stats (scripts), no en el objeto.
ITEM_POWER_SCRIPTED = {('lightball', 2), ('thickclub', 2)}
# Los que tocan el daño pero no siempre: el Metrónomo (usando el mismo movimiento seguido).
ITEM_POWER_SKIP = {'metronome'}
# CURADO: nombres de los objetos que PokeAPI no tiene (WikiDex).
ITEM_NAME_FIX = {'pinkbow': 'Lazo Rosa', 'polkadotbow': 'Cintalunares'}
# Categorías de PokeAPI que no se ponen en el build: Poké Balls, fósiles, tesoros, piedras de evolución...
ITEM_SKIP_CATS = {'standard-balls', 'special-balls', 'apricorn-balls', 'dex-completion', 'loot', 'evolution'}

SD_ITEMS = {}
for g in range(2, MAX_GEN + 1):
    with open(os.path.join(SD_DIR, f'sd_items_{g}.json'), encoding='utf-8') as f:
        SD_ITEMS[g] = {x['id']: x for x in json.load(f)}


def _sd_power(h):
    """Lo que hace un objeto de Showdown con el daño, leído de su código: {(qué, tipo, ×100)}."""
    import re
    out = set()
    for name, code in h.items():
        if name.startswith('condition.'):
            continue
        m = re.search(r'chainModify\(\[(\d+), 4096\]\)', code)
        if m:
            x = round(int(m.group(1)) * 100 / 4096)
        else:
            m = re.search(r'chainModify\(([\d.]+)\)|damage \* ([\d.]+)|modify\(\w+, ([\d.]+)\)', code)
            if not m:
                continue  # no cambia nada (la Vidasfera de la Gen 4 solo se apunta aquí)
            x = round(float(next(v for v in m.groups() if v)) * 100)
        types = [t.lower() for t in re.findall(r'move\??\.type === "(\w+)"', code)]
        if types:
            out |= {('type', t, x) for t in types}
        elif 'category === "Physical"' in code:
            out.add(('phys', None, x))
        elif 'category === "Special"' in code:
            out.add(('spec', None, x))
        elif 'typeMod > 0' in code:
            out.add(('se', None, x))
        else:
            out.add(({'onModifyAtk': 'atk', 'onModifySpA': 'spa', 'onBasePower': 'all'}.get(name, 'dmg'), None, x))
    return out


item_rows = {}
for r in rd('items'):
    item_rows[''.join(ch for ch in r['identifier'] if ch.isalnum())] = r
item_es = {r['item_id']: r['name'] for r in rd('item_names') if r['local_language_id'] == ES}
item_cat = {r['id']: r['identifier'] for r in rd('item_categories')}

out_items = []
for iid in sorted({i for g in SD_ITEMS for i in SD_ITEMS[g]}):
    gens = [g for g in SD_ITEMS if iid in SD_ITEMS[g]]
    row = item_rows.get(iid)
    name = ITEM_NAME_FIX.get(iid) or (item_es.get(row['id']) if row else None)
    sd = SD_ITEMS[gens[-1]][iid]
    if sd.get('ball') or name is None or (row and item_cat[row['category_id']] in ITEM_SKIP_CATS and iid not in ITEM_POWER):
        continue
    # Lo curado tiene que ser justo lo que hace en Showdown, generación a generación.
    for g in gens:
        mine = {(k, a, x) for lo, hi, k, a, x in ITEM_POWER.get(iid, []) if lo <= g <= hi and k != 'gem'}
        theirs = _sd_power(SD_ITEMS[g][iid].get('h', {})) if iid not in ITEM_POWER_SKIP else set()
        if (iid, g) in ITEM_POWER_SCRIPTED:
            theirs = mine
        if mine != theirs:
            raise SystemExit(f'Objeto sin cuadrar: {iid} gen {g}: curado {sorted(mine, key=str)} / Showdown {sorted(theirs, key=str)}')
        gem = SD_ITEMS[g][iid].get('gem')
        if gem and [5, 5, 'gem', gem, 150] not in ITEM_POWER.get(iid, []):
            raise SystemExit(f'Gema sin cuadrar: {iid}')
    for lo, hi, k, a, x in ITEM_POWER.get(iid, []):
        if not set(range(lo, hi + 1)) <= set(gens):
            raise SystemExit(f'Efecto de un objeto en una generación en que no existe: {iid} {lo}-{hi}')
    e = {'k': row['identifier'] if row else iid, 'n': name}
    if gens == list(range(gens[0], gens[-1] + 1)):
        e['g'] = [gens[0], gens[-1]]
    else:
        e['gs'] = gens
    if ITEM_POWER.get(iid):
        e['pw'] = ITEM_POWER[iid]
    if iid in ITEM_USERS:
        e['u'] = ITEM_USERS[iid]
    fl = {SD_ITEMS[g][iid]['fling'] for g in gens if g >= 4 and 'fling' in SD_ITEMS[g][iid]}
    if len(fl) > 1:
        raise SystemExit(f'Lanzamiento distinto según la generación: {iid}')
    if fl:
        e['fl'] = fl.pop()
    ng = {tuple(SD_ITEMS[g][iid]['ng']) for g in gens if g >= 4 and 'ng' in SD_ITEMS[g][iid]}
    if len(ng) > 1:
        raise SystemExit(f'Don Natural distinto según la generación: {iid}')
    if ng:
        e['ng'] = list(ng.pop())
    for f, sk in (('pl', 'plate'), ('dr', 'drive')):
        if sd.get(sk):
            e[f] = sd[sk]
    if sd.get('berry'):
        e['b'] = 1
    out_items.append(e)
assert {i for i in ITEM_POWER} <= {i for g in SD_ITEMS for i in SD_ITEMS[g]}, 'ITEM_POWER con objetos que no existen'
out_items.sort(key=lambda e: e['n'])


# ---------------------------------------------------------------------------
# ZONAS (0.16.0): todas las apariciones de cada juego, sitio a sitio, con sus
# porcentajes, niveles y condiciones, y desde cuándo se llega (el mismo orden
# de la aventura que la disponibilidad). Para la lista de sitios y el buscador
# de zonas de entreno de EVs.

# Lo que no es una tabla de apariciones que se repite (va en la ficha de cada Pokémon).
ZONE_SKIP = {'static', 'gift', 'gift-egg', 'npc-trade', 'roaming-grass', 'roaming-water', 'pokemon-ranger',
             'feebas-tile-fishing'}
ZONE_SEASON = {'season-spring': 'sp', 'season-summer': 'su', 'season-autumn': 'au', 'season-winter': 'wi'}
ZONE_TIME = {'time-morning': 'mo', 'time-day': 'da', 'time-night': 'ni'}
ZONE_GBA = {'slot2-none': '-', 'slot2-ruby': 'ru', 'slot2-sapphire': 'sa', 'slot2-emerald': 'em',
            'slot2-firered': 'fr', 'slot2-leafgreen': 'lg'}
ZONE_COND = {'radar-off': 'r:0', 'radar-on': 'r:1', 'swarm-no': 'w:0', 'swarm-yes': 'w:1',
             'story-progress-before-national-dex': 'n:0', 'story-progress-national-dex': 'n:1',
             'backlot-not-mentioned': 'k:0', 'backlot-mentioned': 'k:1',
             'honey-tree-group-a': 'h:a', 'honey-tree-group-b': 'h:b', 'honey-tree-group-c': 'h:c'}

# El nombre de cada parte de un sitio (los de PokeAPI, en castellano; los que no
# se saben, por lo que son). None: el sitio entero (sin apellido).
FLOOR = {'1f': 'planta 1', '2f': 'planta 2', '3f': 'planta 3', '4f': 'planta 4', '5f': 'planta 5', '6f': 'planta 6',
         'b1f': 'sótano 1', 'b2f': 'sótano 2', 'b3f': 'sótano 3', 'b4f': 'sótano 4', 'b5f': 'sótano 5'}
ZONE_AREA_ES = {
    # Blanco
    ('twist-mountain', 'b1f-3f'): None,   # todo el monte
    ('desert-resort', 'entrance'): 'entrada',
    ('dragonspiral-tower', 'entrance'): 'entrada', ('dragonspiral-tower', 'outside'): 'exterior',
    ('dreamyard', 'b1f'): 'sótano',
    ('giant-chasm', 'forest'): 'bosque', ('giant-chasm', 'forest-cave'): 'cueva del bosque',
    ('giant-chasm', 'outside'): 'exterior',
    ('pinwheel-forest', 'inside'): 'interior', ('pinwheel-forest', 'outside'): 'exterior',
    # Castillo Ancestral (Bulbapedia, Serebii, veekun): A = 1F-S1, B = S2-S5, C = S6 y el laberinto, D = abajo del todo.
    ('relic-castle', 'a'): 'planta 1 y sótano 1', ('relic-castle', 'b'): 'sótanos 2 a 5',
    ('relic-castle', 'c'): 'sótano 6 y laberinto', ('relic-castle', 'd'): 'el fondo',
    ('unova-route-10', 'victory-road-gate'): 'junto a la entrada de la Calle Victoria',
    ('unova-victory-road', 'outside'): 'exterior', ('unova-victory-road', '1f-unknown-room'): 'interior (con agua)',
    ('unova-victory-road', 'unknown-area-53'): 'interior (con agua)',
    ('unova-victory-road', '4f-middle-room'): 'interior',
    # Perla
    ('lake-verity', 'before-galactic-intervention'): 'antes del Equipo Galaxia',
    ('lake-verity', 'after-galactic-intervention'): 'después del Equipo Galaxia',
    ('ruin-maniac-cave', '0-9-different-unown-caught'): 'con 0-9 Unown distintos atrapados',
    ('ruin-maniac-cave', '10-25-different-unown-caught'): 'con 10-25 Unown distintos atrapados',
    ('maniac-tunnel', '26-plus-different-unown-caught'): 'con 26 o más Unown distintos atrapados',
    ('mt-coronet', '1f-from-exterior'): 'planta 1 (bajando del exterior)',
    ('mt-coronet', '1f-route-207'): 'planta 1 (lado de la Ruta 207)',
    ('mt-coronet', '1f-route-211'): 'planta 1 (lado de la Ruta 211)',
    ('mt-coronet', '1f-route-216'): 'planta 1 (lado de la Ruta 216)',
    ('mt-coronet', '4f-small-room'): 'planta 4 (sala pequeña)',
    ('mt-coronet', 'exterior-snowfall'): 'exterior (nevada)', ('mt-coronet', 'exterior-blizzard'): 'exterior (ventisca)',
    ('old-chateau', 'entrance'): 'entrada', ('old-chateau', 'dining-room'): 'comedor',
    ('old-chateau', '2f'): 'planta 2', ('old-chateau', '2f-left-room'): 'habitación de la izquierda',
    ('old-chateau', '2f-leftmost-room'): 'habitación del extremo izquierdo',
    ('old-chateau', '2f-middle-room'): 'habitación del medio', ('old-chateau', '2f-private-room'): 'dormitorio',
    ('old-chateau', '2f-right-room'): 'habitación de la derecha',
    ('old-chateau', '2f-rightmost-room'): 'habitación del extremo derecho',
    ('iron-island', 'b1f-left'): 'sótano 1 (izquierda)', ('iron-island', 'b1f-right'): 'sótano 1 (derecha)',
    ('iron-island', 'b2f-left'): 'sótano 2 (izquierda)', ('iron-island', 'b2f-right'): 'sótano 2 (derecha)',
    ('sinnoh-victory-road', 'inside'): 'la parte del fondo',
    ('sinnoh-victory-road', 'inside-b1f'): 'la parte del fondo (sótano 1)',
    ('sinnoh-victory-road', 'inside-exit'): 'la parte del fondo (salida)',
    ('stark-mountain', ''): 'exterior', ('stark-mountain', 'entrance'): 'entrada',
    ('stark-mountain', 'inside'): 'cueva principal',
    ('turnback-cave', 'before-pillar-1'): 'antes del primer pilar', ('turnback-cave', 'pillar-1'): 'primer pilar',
    ('turnback-cave', 'between-pillars-1-and-2'): 'entre el primer y el segundo pilar',
    ('turnback-cave', 'pillar-2'): 'segundo pilar',
    ('turnback-cave', 'between-pillars-2-and-3'): 'entre el segundo y el tercer pilar',
    ('turnback-cave', 'pillar-3'): 'tercer pilar', ('turnback-cave', 'after-pillar-3'): 'después del tercer pilar',
}


def zone_area_label(loc, aid):
    if (loc, aid) in ZONE_AREA_ES:
        return ZONE_AREA_ES[(loc, aid)]
    if aid in ('', 'area'):
        return None
    if aid in FLOOR:
        return FLOOR[aid]
    m = re.match(r'(north|south|east|west)-towards-(.+)$', aid)
    if m:
        side = {'north': 'norte', 'south': 'sur', 'east': 'este', 'west': 'oeste'}[m.group(1)]
        to = PEARL_LOC.get(m.group(2), (None,))[0]
        if to is None:
            raise SystemExit(f'Hacia dónde: {loc} {aid}')
        return f'{side} (hacia {to})'
    m = re.match(r'area-(\d)$', aid)
    if m:
        return f'zona {m.group(1)}'
    m = re.match(r'(b?\d)f-([a-e])$', aid)
    if m:
        return f'{FLOOR[m.group(1) + "f"]} ({m.group(2).upper()})'
    if aid.startswith('unknown-area-'):
        return 'interior'
    raise SystemExit(f'Parte de un sitio sin nombre: {loc} {aid}')


def merge_labels(parts):
    """El nombre de varias partes de un sitio que tienen lo mismo: "sótanos 1 a 3", "zonas 1 y 2"..."""
    if len(parts) == 1:
        return parts[0]
    named = list(dict.fromkeys(p for p in parts if p))
    if not named:
        return None
    if len(named) == 1:
        return named[0]
    bases = {p.split(' (')[0] for p in named}
    if len(bases) == 1:
        return bases.pop()
    m = [re.match(r'(planta|sótano|zona) (\d+)', p) for p in named]
    if all(m) and len({x.group(1) for x in m}) == 1:
        word = m[0].group(1)
        nums = sorted({int(x.group(2)) for x in m})
        plural = {'planta': 'plantas', 'sótano': 'sótanos', 'zona': 'zonas'}[word]
        if len(nums) >= 3 and nums == list(range(nums[0], nums[-1] + 1)):
            return f'{plural} {nums[0]} a {nums[-1]}'
        return f'{plural} ' + ', '.join(map(str, nums[:-1])) + f' y {nums[-1]}'
    if len(named) <= 3:
        return ', '.join(named[:-1]) + ' y ' + named[-1]
    return f'{len(parts)} salas'


def zone_tokens(conds):
    """Las condiciones de una fila: 'tipo:valor' (las del mismo tipo suman, las de tipos distintos, todas)."""
    out = []
    pool = False
    for c in conds:
        if c in ZONE_SEASON:
            out.append('s:' + ZONE_SEASON[c])
        elif c in ZONE_TIME:
            out.append('t:' + ZONE_TIME[c])
        elif c in ZONE_GBA:
            out.append('g:' + ZONE_GBA[c])
        elif c in ZONE_COND:
            out.append(ZONE_COND[c])
        elif c.startswith('great-marsh-daily-slot-'):
            pool = True   # el Pokémon del día del Gran Pantano
        else:
            raise SystemExit(f'Condición de encuentro sin curar: {c}')
    if 'k:1' in out:
        pool = True       # el del día del Jardín Trofeo (en lugar de los de 'k:0')
    return sorted(set(out)), pool


def zones_of(version_id, game):
    """Las zonas de un juego: [{n, s, ord, ms: [{m, o, r: [[pid, %, nv1, nv2, cond]], p: [...]}]}]."""
    pearl = game == 'pearl'
    by_area = defaultdict(lambda: defaultdict(list))
    for e in rd('encounters'):
        if int(e['version_id']) != version_id:
            continue
        pid = int(e['pokemon_id'])
        area = areas[int(e['location_area_id'])]
        loc = locations[int(area['location_id'])]['identifier']
        aid = area['identifier']
        slot = slots[int(e['encounter_slot_id'])]
        m = methods[int(slot['encounter_method_id'])]
        if m in ZONE_SKIP:
            continue
        conds = cond_map.get(int(e['id']), [])
        by_area[(loc, aid)][m].append((int(slot['slot'] or 0), int(slot['rarity']), pid,
                                       int(e['min_level']), int(e['max_level']), conds))
    zones = []
    for (loc, aid), ms in by_area.items():
        table = PEARL_LOC if pearl else LOC
        if loc not in table:
            raise SystemExit(f'Sitio sin curar: {loc}')
        name, base, post = table[loc]
        if pearl and (loc, aid) in PEARL_AREA:
            base, post = PEARL_AREA[(loc, aid)]
        if not pearl and (loc, aid) in WHITE_AREA_ORDER:
            base = WHITE_AREA_ORDER[(loc, aid)]
        out_ms = []
        for m, rows in sorted(ms.items(), key=lambda kv: ZONE_METHOD_ORDER.index(kv[0])):
            order, mpost = base, post
            if not pearl:
                if (loc, aid) in AREA_POST and (loc != 'dreamyard' or m == 'dark-grass'):
                    mpost = True
                if m in ('surf', 'surf-spots', 'super-rod', 'super-rod-spots') or (loc, aid, m) in SURF_ONLY:
                    order = max(order, SURF_ORDER)
                if m in ('super-rod', 'super-rod-spots'):
                    mpost = True
            else:
                if m in ('surf', 'old-rod', 'good-rod', 'super-rod'):
                    order = max(order, PEARL_SURF if m == 'surf' else PEARL_ROD.get(m, order))
                if m == 'super-rod':
                    mpost = True
                if m == 'honey-tree':
                    order = max(order, PEARL_HONEY)
            o = order + (500 if mpost and order < 400 else 0)
            merged = {}
            pools = defaultdict(lambda: [0, 99, 0, set(), None])
            for sl, rar, pid, lo, hi, conds in rows:
                toks, pool = zone_tokens(conds)
                if pool:
                    # Un hueco que cambia cada día: uno de varios, cada uno con lo suyo (tras la Nacional...).
                    key = (sl, ' '.join(t for t in toks if t.startswith('k:')))
                    pl = pools[key]
                    pl[0] = rar
                    pl[1], pl[2] = min(pl[1], lo), max(pl[2], hi)
                    pl[3].add((pid, ' '.join(t for t in toks if t.startswith('n:'))))
                    pl[4] = key[1]
                    continue
                key = (pid, ' '.join(toks))
                cur = merged.get(key)
                merged[key] = [pid, rar + (cur[1] if cur else 0), min(lo, cur[2]) if cur else lo,
                               max(hi, cur[3]) if cur else hi, key[1]]
            # Los huecos del día: los del mismo hueco y condición, juntos; luego, los iguales, sumados.
            pool_out = {}
            for (sl, cond), (rar, lo, hi, pids, _) in pools.items():
                k = (cond, tuple(sorted(pids)))
                cur = pool_out.get(k)
                pool_out[k] = [rar + (cur[0] if cur else 0), min(lo, cur[1]) if cur else lo,
                               max(hi, cur[2]) if cur else hi, cond, [list(x) for x in sorted(pids)]]
            r = sorted(merged.values(), key=lambda x: (-x[1], x[4], x[0]))
            entry = {'m': m, 'o': o, 'r': r}
            if pool_out:
                entry['p'] = sorted(pool_out.values(), key=lambda x: (x[3], -x[0]))
            out_ms.append(entry)
        zones.append({'loc': loc, 'aid': aid, 'n': name, 's': zone_area_label(loc, aid), 'ms': out_ms})
    # Las partes de un sitio con todo igual, en una sola zona.
    joined = {}
    for z in zones:
        key = (z['loc'], json.dumps(z['ms'], sort_keys=True))
        if key in joined:
            joined[key]['parts'].append(z['s'])
        else:
            z['parts'] = [z['s']]
            joined[key] = z
    out = []
    for z in joined.values():
        s = merge_labels(z['parts'])
        zo = {'n': z['n'], 'o': min(mm['o'] for mm in z['ms']), 'ms': z['ms']}
        if s:
            zo['s'] = s
        if z['loc'] == 'great-marsh':
            zo['safari'] = 1
        note = ZONE_NOTE.get((game, z['loc']))
        if note:
            zo['note'] = note
        out.append(zo)
    if game == 'white':
        # CURADO: el Bosque Blanco no está en PokeAPI (los mismos que en la disponibilidad).
        out.append({'n': 'Bosque Blanco', 'o': 450, 'note': ZONE_NOTE[('white', 'white-forest')], 'ms': [
            {'m': m, 'o': 450, 'r': [], 'p': [[100, 5, 5, '', [[pid_by_ident[i], ''] for i in sorted(ids)]]]}
            for m, ids in (('walk', WHITE_FOREST), ('surf', WHITE_FOREST_SURF))]})
    # Si dos zonas de un sitio se llaman igual, se distinguen por los niveles.
    names = defaultdict(list)
    for z in out:
        names[(z['n'], z.get('s'))].append(z)
    for same in names.values():
        if len(same) > 1:
            for z in same:
                rows = z['ms'][0]['r']   # los niveles de su primera forma (caminando, casi siempre)
                z['s'] = (z.get('s') or 'zona') + f' (Nv. {min(r[2] for r in rows)}-{max(r[3] for r in rows)})'
    out.sort(key=lambda z: (z['o'], z['n'], z.get('s') or ''))
    return out


ZONE_METHOD_ORDER = ['walk', 'dark-grass', 'grass-spots', 'cave-spots', 'bridge-spots', 'surf', 'surf-spots',
                     'old-rod', 'good-rod', 'super-rod', 'super-rod-spots', 'honey-tree']
# Castillo Ancestral, sótanos 2-5: se baja en la historia tras la Torre Duodraco (7 medallas; Gamer Guides).
WHITE_AREA_ORDER = {('relic-castle', 'b'): 265}
ZONE_NOTE = {
    ('pearl', 'great-marsh'): 'Es la Zona Safari: no hay combates (no da EVs ni experiencia).',
    ('pearl', 'trophy-garden'): 'Tras la Pokédex Nacional, el dueño de la Mansión Pokémon te dice cada día un Pokémon que sale aquí.',
    ('white', 'white-forest'): 'Lo que sale depende de quién viva en el Bosque Blanco.',
}
for _ident, _route in {**SWARMS_BOTH, **SWARMS_WHITE}.items():
    ZONE_NOTE.setdefault(('white', f'unova-route-{_route}'), '')
for _k in [k for k, v in ZONE_NOTE.items() if v == '']:
    _sw = [species_es[sid_by_ident[i]]['name'] for i, r in {**SWARMS_BOTH, **SWARMS_WHITE}.items()
           if f'unova-route-{r}' == _k[1]]
    ZONE_NOTE[_k] = f'Tras la historia, a veces hay una aparición masiva de {" y ".join(_sw)} (no se sabe cuánto sale).'


def check_zone_sums(zs, game):
    """En cada combinación de condiciones, cada tabla suma 100 % (o 0: no hay)."""
    import itertools
    if game == 'white':
        dims = {'s': ['sp', 'su', 'au', 'wi']}
    else:
        dims = {'t': ['mo', 'da', 'ni'], 'n': ['0', '1'], 'g': ['-', 'ru', 'sa', 'em', 'fr', 'lg'], 'r': ['0', '1'],
                'w': ['0', '1'], 'k': ['0'], 'h': ['a', 'b', 'c']}
    keys = list(dims)
    for z in zs:
        for mm in z['ms']:
            for combo in itertools.product(*(dims[k] for k in keys)):
                sc = dict(zip(keys, combo))

                def on(cond):
                    by = defaultdict(set)
                    for t in cond.split():
                        a, b = t.split(':')
                        by[a].add(b)
                    return all(sc.get(a) in v for a, v in by.items())
                tot = sum(r[1] for r in mm['r'] if on(r[4])) + sum(p[0] for p in mm.get('p', []) if on(p[3]))
                if tot not in (0, 100):
                    raise SystemExit(f'{game}: {z["n"]} {z.get("s")} {mm["m"]} suma {tot} con {sc}')


ZONES = {'white': zones_of(18, 'white'), 'pearl': zones_of(13, 'pearl')}
for _g, _zs in ZONES.items():
    check_zone_sums(_zs, _g)

data = {
    'v': 1,
    'types': [{'k': t, 'n': type_es[i + 1]} for i, t in enumerate(TYPES)],
    'chart': chart,
    'abilities': out_abilities,
    'moves': out_moves,
    'items': out_items,
    'mechanics': {k: {'n': t, 't': [list(r) for r in rs]} for k, (t, rs) in MECHANICS.items()},
    'versions': [{'id': vg, 'n': VG_INFO[vg][0], 's': VG_INFO[vg][1], 'g': vg_gen[vg]} for vg in VGS],
    'eggGroups': {egg_groups[k]: egg_es[k] for k in egg_groups if k in egg_es},
    'growth': {k: GROWTH_ES[k] for k in GROWTH_ES},
    'colors': {colors[k]: color_es[k] for k in colors},
    'games': {
        # 'story': cuándo acaba la historia y llega la Pokédex Nacional (para explicar "Tras la historia" y la
        # Pokédex regional en los filtros). Blanco: WikiDex (Carrasco Encina) y Bulbapedia (Cedric Juniper): tras
        # vencer a N y a Ghechis, al salir de casa. Perla: Bulbapedia y WikiDex (Pueblo Arena): siendo Campeón y
        # con los 150 primeros de la Pokédex de Sinnoh vistos (Manaphy no cuenta), Oak en el laboratorio de Serbal.
        'white': {'n': 'Pokémon Blanco', 'gen': 5, 'dex': 'unova', 'vg': 11, 'region': 'Teselia',
                  'story': 'La historia acaba al vencer a N y a Ghechis, justo después del Alto Mando. Al salir '
                           'de casa, Carrasco Encina (el padre de la Profesora Encina) te da la Pokédex Nacional, '
                           'y desde entonces salen los de fuera de Teselia. Antes, ninguno.',
                  'starters': ['snivy', 'tepig', 'oshawott'], 'fossils': ['tirtouga', 'archen'],
                  'fossilWhere': 'en el Castillo Ancestral eliges uno de los dos (Tapa o Pluma)',
                  'pair': 'Pokémon Negro', 'transfer': 'el Poké Transfer',
                  'none': 'Solo trayéndolo con el Poké Transfer desde un juego de la 4.ª generación (o por evento).',
                  'none5': 'Solo por evento (repartos oficiales).',
                  'msrc': white_move_sources(), 'daycare': {'w': 'Guardería de la Ruta 3', 'ord': 60},
                  # Los EVs que da cada uno, cuando en Blanco no son los de Negro 2/Blanco 2 (los de la Gen 5 de
                  # PokeAPI). Serebii: Watchog da 1 de Ataque en Negro y Blanco y 2 en Negro 2 y Blanco 2.
                  'evs': {pid_by_ident['watchog']: [0, 1, 0, 0, 0, 0]}},
        'pearl': {'n': 'Pokémon Perla', 'gen': 4, 'dex': 'sinnoh', 'vg': 8, 'region': 'Sinnoh',
                  'story': 'La historia acaba al ser Campeón (tras el Alto Mando y Cintia). La Pokédex Nacional '
                           'llega cuando, además, tienes vistos los 150 de la Pokédex de Sinnoh (Manaphy no '
                           'cuenta): te la da el Profesor Oak en el laboratorio del Profesor Serbal, en Pueblo '
                           'Arena. Desde entonces salen los de fuera de Sinnoh. Antes, ninguno.',
                  'starters': ['turtwig', 'chimchar', 'piplup'],
                  'pair': 'Pokémon Diamante', 'transfer': 'el Parque Compi',
                  'none': 'Solo de otro juego: con el Parque Compi desde uno de GBA, intercambiando con Platino, '
                          'HeartGold o SoulSilver, o por evento.',
                  'tmOnce': True,
                  'msrc': move_sources(8, PEARL_TM, PEARL_TUTOR),
                  'daycare': {'w': 'Guardería de Pueblo Sosiego', 'ord': 95}},
    },
    'pokemon': out_pokemon,
    'zones': ZONES,
}
assert {str(a) for a in used_abilities} <= set(out_abilities)
with open(OUT, 'w', encoding='utf-8') as f:
    json.dump(data, f, ensure_ascii=False, separators=(',', ':'))
print('Pokémon (con formas):', len(out_pokemon), '· movimientos:', len(out_moves),
      '· habilidades:', len(out_abilities), '· objetos:', len(out_items), '· bytes:', os.path.getsize(OUT))

LEARN_OUT = os.path.join(os.path.dirname(OUT), 'learnsets.txt')
lines = 0
with open(LEARN_OUT, 'w', encoding='utf-8') as f:
    f.write('# Qué aprende cada Pokémon en cada juego (de tools/build_data.py).\n')
    f.write('# <id del Pokémon> <juego> <forma> <movimientos>; formas: L nivel (nivel:movimiento), '
            'M MT/MO, E huevo, B huevo con Bola Luminosa, T tutor, F al cambiar de forma\n')
    for e in out_pokemon:
        for vg in VGS:
            per = learn.get((e['id'], vg))
            if not per:
                continue
            for meth in 'LMEBTF':
                rows = per.get(meth)
                if not rows:
                    continue
                if meth == 'L':
                    toks = [f'{lv}:{mid}' for lv, od, mid in sorted(rows)]
                else:
                    toks = [str(mid) for mid in sorted({mid for _, _, mid in rows})]
                f.write(f"{e['id']} {vg} {meth} {' '.join(toks)}\n")
                lines += 1
print('learnsets.txt:', lines, 'líneas · bytes:', os.path.getsize(LEARN_OUT))
