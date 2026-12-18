"""Builds the app's food library, app/src/main/assets/food-db.json, from the picks in food-library/.

    python -I food-library/tools/build.py TW_ZIP USDA_ZIP

TW_ZIP: the Taiwan FDA food composition data set (食品營養成分資料集), the zip of its CSV.
USDA_ZIP: FoodData Central, SR Legacy, the CSV zip (FoodData_Central_sr_legacy_food_csv_2018-04.zip).
Where to get them: food-library/README.md.

Prints each pick with the source's own name, so a wrong number shows, and stops on a name or alias
used twice. Values are per 100 g of the food as described: kcal, protein, carbs (including fibre),
fat, fibre and sugar in grams, sodium in mg.
"""
import csv
import io
import json
import os
import re
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
LIB = os.path.dirname(HERE)
OUT = os.path.join(os.path.dirname(LIB), 'app', 'src', 'main', 'assets', 'food-db.json')

TW_FIELDS = {'修正熱量': 'kcal', '粗蛋白': 'p', '總碳水化合物': 'c', '粗脂肪': 'f', '膳食纖維': 'fiber', '糖質總量': 'sugar', '鈉': 'na'}
USDA_FIELDS = {'1008': 'kcal', '1003': 'p', '1005': 'c', '1004': 'f', '1079': 'fiber', '2000': 'sugar', '1093': 'na'}

SOURCES = [
    {'id': 'tw', 'zh': '台湾食品药物管理署「食品营养成分资料集」（政府资料开放授权条款第 1 版）',
     'en': 'Taiwan FDA Food Nutrient Database (Open Government Data License, version 1.0)',
     'it': 'Banca dati nutrizionale della FDA di Taiwan (Open Government Data License, versione 1.0)'},
    {'id': 'usda', 'zh': '美国农业部 USDA FoodData Central，SR Legacy（公共领域）',
     'en': 'USDA FoodData Central, SR Legacy (public domain)',
     'it': 'USDA FoodData Central, SR Legacy (pubblico dominio)'},
    {'id': 'dish', 'zh': '练迹按常见份量估算', 'en': 'Lianji’s estimates from common servings',
     'it': 'Stime di Lianji su porzioni comuni'},
]


def picks(name):
    """(group, key, fields) for each line of food-library/NAME; fields split on |."""
    group = None
    with open(os.path.join(LIB, name), encoding='utf-8') as fh:
        for n, raw in enumerate(fh, 1):
            line = raw.strip()
            if not line or line.startswith('#'):
                continue
            if line.startswith('=='):
                group = line[2:].strip()
                continue
            parts = [p.strip() for p in line.split('|')]
            # No aliases, only servings: "ID 名称 | English | 1 汤匙=13".
            if len(parts) == 3 and '=' in parts[2]:
                parts = parts[:2] + ['', parts[2]]
            yield group, n, parts


def portions(text):
    out = []
    for item in filter(None, (t.strip() for t in (text or '').split('、'))):
        label, grams = item.rsplit('=', 1)
        out.append({'label': label.strip(), 'g': float(grams)})
    return out


def aliases(text):
    return [a.strip() for a in (text or '').split('、') if a.strip()]


def num(text):
    text = (text or '').strip()
    try:
        return float(text)
    except ValueError:
        return None


def read_tw(path, want):
    z = zipfile.ZipFile(path)
    rows = csv.DictReader(io.TextIOWrapper(z.open(z.namelist()[0]), encoding='utf-8-sig', newline=''))
    found = {}
    for row in rows:
        k = row['整合編號']
        if k not in want:
            continue
        f = found.setdefault(k, {'source_name': row['樣品名稱']})
        key = TW_FIELDS.get(row['分析項'])
        if key:
            f[key] = num(row['每100克含量'])
        elif row['分析項'] == '熱量':
            f['kcal_plain'] = num(row['每100克含量'])
    return found


def read_usda(path, want):
    z = zipfile.ZipFile(path)
    names = {os.path.basename(n): n for n in z.namelist()}
    found = {}
    with z.open(names['food.csv']) as fh:
        for row in csv.DictReader(io.TextIOWrapper(fh, encoding='utf-8', newline='')):
            if row['fdc_id'] in want:
                found[row['fdc_id']] = {'source_name': row['description']}
    with z.open(names['food_nutrient.csv']) as fh:
        for row in csv.DictReader(io.TextIOWrapper(fh, encoding='utf-8', newline='')):
            f = found.get(row['fdc_id'])
            key = USDA_FIELDS.get(row['nutrient_id'])
            if f is not None and key:
                f[key] = num(row['amount'])
    return found


def entry(src, key, group, name, en, aka, port, v):
    kcal = v.get('kcal')
    if kcal is None:
        kcal = v.get('kcal_plain')
    if kcal is None:
        sys.exit(f'{src}:{key} {name}: no energy')
    r1 = lambda x: round(x or 0.0, 1)
    food = {
        'id': f'{src}:{key}', 'name': name, 'en': en, 'aka': aka, 'group': group,
        'kcal': round(kcal), 'p': r1(v.get('p')), 'c': r1(v.get('c')), 'f': r1(v.get('f')),
    }
    for k in ('fiber', 'sugar'):
        if v.get(k) is not None:
            food[k] = r1(v[k])
    if v.get('na') is not None:
        food['na'] = round(v['na'])
    if port:
        food['portions'] = port
    return food


def main(tw_zip, usda_zip):
    foods = []
    tw_lines = list(picks('tw.txt'))
    usda_lines = list(picks('usda.txt'))
    tw = read_tw(tw_zip, {p[0].split()[0] for _, _, p in tw_lines})
    usda = read_usda(usda_zip, {p[0].split()[0] for _, _, p in usda_lines})

    for src, lines, data in (('tw', tw_lines, tw), ('usda', usda_lines, usda)):
        for group, n, parts in lines:
            key, name = parts[0].split(maxsplit=1)
            if key not in data:
                sys.exit(f'{src}.txt:{n}: {key} is not in the data')
            v = data[key]
            foods.append(entry(src, key, group, name, parts[1], aliases(parts[2] if len(parts) > 2 else ''),
                               portions(parts[3] if len(parts) > 3 else ''), v))
            print(f'{src}:{key:9} {name} ← {v["source_name"][:70]}')

    for group, n, parts in picks('dishes.txt'):
        kcal, p, c, f = (float(x) for x in parts[4].split())
        foods.append(entry('dish', parts[0], group, parts[0], parts[1], aliases(parts[2]), portions(parts[3]),
                           {'kcal': kcal, 'p': p, 'c': c, 'f': f}))

    foods = with_italian(foods)
    check(foods)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, 'w', encoding='utf-8', newline='\n') as fh:
        json.dump({'sources': SOURCES, 'foods': foods}, fh, ensure_ascii=False, separators=(',', ':'))
        fh.write('\n')
    print(f'{len(foods)} foods → {os.path.relpath(OUT, os.path.dirname(LIB))} ({os.path.getsize(OUT) // 1024} KB)')


def with_italian(foods):
    """Each food with its Italian name from food-library/italian.txt ("id | nome"), right after the English."""
    italian = {}
    with open(os.path.join(LIB, 'italian.txt'), encoding='utf-8') as fh:
        for line in fh:
            if line.strip() and not line.startswith('#'):
                key, name = (x.strip() for x in line.split('|', 1))
                italian[key] = name
    out = []
    for food in foods:
        f = {}
        for k, v in food.items():
            f[k] = v
            if k == 'en':
                f['it'] = italian.get(food['id'], '')
        out.append(f)
    return out


def check(foods):
    """Every word finds one food: names and aliases are each used once. Flags energy far from 4/4/9."""
    seen = {}
    bad = []
    for food in foods:
        for word in [food['name']] + food['aka']:
            w = word.lower()
            if w in seen and seen[w] is not food:
                bad.append(f'“{word}”: {seen[w]["name"]} and {food["name"]}')
            seen[w] = food
        if not food['en']:
            bad.append(f'{food["name"]}: no English')
        if not food['it']:
            bad.append(f'{food["name"]}: no Italian (food-library/italian.txt)')
        if re.search(r'[|=]', food['name']):
            bad.append(f'{food["name"]}: odd name')
        est = 4 * food['p'] + 4 * (food['c'] - food.get('fiber', 0)) + 2 * food.get('fiber', 0) + 9 * food['f']
        if abs(est - food['kcal']) > max(20, 0.15 * food['kcal']):
            print(f'  energy? {food["name"]}: {food["kcal"]} kcal, 4/4/9 gives {est:.0f}')
    if bad:
        sys.exit('\n'.join(bad))


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
