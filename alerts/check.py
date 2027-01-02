#!/usr/bin/env python3
"""Reads the official pages of the physics exams (GATE, JEST, CSIR NET, TIFR, BARC, JAM, CUET PG) and writes alerts.json for the app. Standard library only.
usage: check.py FOLDER   (FOLDER holds alerts.json and state.json; run by .github/workflows/alerts.yml)
A failed page never removes anything: the last good result stays."""
import sys, re, json, html, hashlib, datetime as D, difflib, urllib.request, urllib.parse, os, ssl
OUT = sys.argv[1]; NOW = D.datetime.now(D.timezone(D.timedelta(hours=5, minutes=30))); TODAY = NOW.date().isoformat()
OFFICIAL = re.compile(r'(^|\.)(gov\.in|nic\.in|ac\.in|res\.in|jest\.org\.in|barcocesexam\.in)$')
MON = {m: i + 1 for i, m in enumerate('january february march april may june july august september october november december'.split())}
load = lambda f, d: json.load(open(f'{OUT}/{f}', encoding='utf8')) if os.path.exists(f'{OUT}/{f}') else d
state = load('state.json', {'seen': {}}); data = load('alerts.json', {'alerts': [], 'dates': [], 'ok': {}})
hand = json.load(open(os.path.dirname(os.path.abspath(__file__)) + '/hand.json', encoding='utf8'))   # facts checked by a person

def page(u):
    r = urllib.request.Request(u, headers={'User-Agent': 'Mozilla/5.0 (compatible; exam-date-checker)', 'Accept-Language': 'en'})
    t = urllib.request.urlopen(r, timeout=40).read().decode('utf8', 'replace')
    return re.sub(r'(?is)<!--.*?-->|<(script|style|noscript)\b.*?</\1>', ' ', t)      # hidden and commented-out notices do not count
txt = lambda x: re.sub(r'\s+', ' ', html.unescape(re.sub(r'<[^>]+>', ' ', x))).replace(' .', '.').strip()
def link(base, h):
    u = urllib.parse.urljoin(base, html.unescape(h or '').strip()); p = urllib.parse.urlparse(u)
    return u if p.scheme == 'https' and p.hostname and OFFICIAL.search(p.hostname) else base
def iso(s):
    s = re.sub(r'(?i)\b(jan|feb|mar|apr|jun|jul|aug|sept?|oct|nov|dec)\b\.?', lambda m: next(x for x in MON if x.startswith(m[1].lower()[:3])), s)
    r = [(int(a), MON[b.lower()], int(c)) for a, b, c in re.findall(r'(\d{1,2})\s*(?:st|nd|rd|th)?\s+(' + '|'.join(MON) + r')\s+(20\d\d)', s, re.I)]
    out = []
    for a, b, c in r:
        try: out.append(D.date(c, b, a).isoformat())
        except ValueError: pass
    return out
nice = lambda i: f"{int(i[8:])} {list(MON)[int(i[5:7]) - 1].capitalize()} {i[:4]}"

def gate():
    B = hand['gate']; t = page(B); N = []
    for x in re.findall(r'(?is)<span class="ticker-item">(.*?)</span>\s*(?=<span class="ticker-sep"|<span class="ticker-item"|</div)', t):
        h = re.search(r'href=["\']([^"\']+)', x); s = re.sub(r'\s*\bNew\b\s*$', '', txt(x))
        if len(s) > 15: N.append((s, link(B, h[1] if h else '')))
    dates = []
    for r in re.findall(r'(?is)<tr.*?</tr>', page(B + 'important_dates')):
        c = [txt(x) for x in re.findall(r'(?is)<t[dh].*?</t[dh]>', r)]
        if len(c) < 2 or c[0] == 'Activity' or iso(c[0]): continue
        d = iso(c[1]); what = c[0]
        if d:
            rng = ' to ' in c[1] and len(d) >= 2                       # "10th to 14th": first and last; otherwise the last date is the current one
            dates.append({'exam': 'GATE', 'what': what, 'date': d[0] if rng else d[-1], 'end': d[-1] if rng else None, 'url': B + 'important_dates'})
        elif 'TBA' in c[1]: dates.append({'exam': 'GATE', 'what': what, 'date': None, 'end': None, 'url': B + 'important_dates'})
    dates = [x for x in dates if 'Examinations' not in x['what']]       # the physics day comes from hand.json
    assert dates, 'no dates'
    return N, dates
def jest():
    B = 'https://www.jest.org.in/'; t = page(B); p = txt(t); N = []; dates = []
    m = re.search(r'Application Portal:\s*(.{5,120}?)\s+Please visit', p)
    if m: N.append(('Application portal: ' + m[1], B))
    m = re.search(r'JEST 20\d\d Examination Schedule:\s*(.{5,70}?\))', p)
    if m: N.append((m[0], B))
    T = re.findall(r'(?is)<h5>(.*?)</h5>(.*?)(?=<h5>|$)', t)
    assert T or N, 'nothing found'
    for h, rest in T:
        d = re.search(r'datetime="(20\d\d-\d\d-\d\d)', rest[:900]); h = txt(h)
        if 'Exam date' in h: continue
        dates.append({'exam': 'JEST', 'what': re.sub(r'\s*\(TBA\)', '', h), 'date': d[1] if d else None, 'end': None, 'url': B})
        N.append((h + (': ' + nice(d[1]) if d else ''), B))
    for a, h in re.findall(r'(?is)<a\b[^>]*href=["\']([^"\']+\.pdf)["\'][^>]*>(.*?)</a>', t):
        if len(txt(h)) > 8: N.append(('New file: ' + txt(h), link(B, a)))
    return N, dates
def barc():
    B = 'https://www.barcocesexam.in/science/index.html'; p = txt(page(B)); N = []; dates = []
    m = re.search(r'Important Dates OCES-20\d\d\s+(.*?)\s+(?:Showing|Important Instructions)', p); assert m, 'no dates table'
    at = 0
    for d in re.finditer(r'(\d{1,2})(?:\s*[–&-]\s*(\d{1,2}))?\s+([A-Z][a-z]{2,8})\.?\s+(20\d\d)', m[1]):
        w = m[1][at:d.start()].strip(' :-'); at = d.end(); a = iso(f'{d[1]} {d[3]} {d[4]}'); b = iso(f'{d[2]} {d[3]} {d[4]}') if d[2] else [None]
        if w and a: dates.append({'exam': 'BARC', 'what': 'BARC ' + w, 'date': a[0], 'end': b[0], 'url': B})
    assert dates, 'no dates'
    m = re.search(r'Important Announcement\s+(.{10,200}?)\s+(?=Bhabha|BARC OCES)', p)
    if m: N.append((m[1], B))
    return N, dates
def tifr():
    B = 'https://www.tifr.res.in/academics/'; N = []
    for f in ('gs_admissions.php', 'gs_external_exam.php', 'gs_provisional_keys.php'):
        t = page(B + f)
        for x in re.split(r'(?i)</?(?:p|li|div|td|tr|h\d|br|ul|ol|table|section)\b[^>]*>', t):
            h = re.search(r'href=["\']([^"\']+)', x); s = txt(x)
            if 12 < len(s) < 220 and re.search(r'(?i)20\d\d|answer key|result|hall ticket|shortlist|interview|last date', s): N.append(('TIFR GS: ' + s, link(B, h[1] if h else f)))
    assert N, 'nothing found'
    return N, []
def jam():
    B = 'https://jam.iitkgp.ac.in/'; dates = {}
    for d, my, w in re.findall(r'(?is)class="date[^"]*">\s*<span>\s*(\d+)\s*</span>\s*<small>(.*?)</small>\s*</div>\s*<div class="text-list[^"]*">(.*?)</div>', page(B)):
        i = iso(f'{d} {txt(my)}'); w = txt(w).capitalize()
        if i: dates[w] = {'exam': 'JAM', 'what': 'JAM: ' + w, 'date': i[0], 'end': None, 'url': B}
    assert dates, 'no dates'
    return [], [x for k, x in dates.items() if k + 's' not in dates]
def cuet(): return nta('https://exams.nta.nic.in/cuet-pg/', 'CUET')
def net(): return nta('https://csirnet.nta.nic.in/', 'CSIR')
def nta(B, word):
    N = []; y = NOW.year
    for h, a in re.findall(r'(?is)<a\b[^>]*href=["\']([^"\']+)["\'][^>]*>(.*?)</a>', page(B)):
        a = txt(a)
        if len(a) > 22 and word in a and re.search(rf'\b({y - 1 if NOW.month < 4 else y}|{y}|{y + 1})\b', a): N.append((a, link(B, h)))
    assert N, 'no notices'
    return N, []

norm = lambda s: re.sub(r'[^a-z0-9]+', ' ', s.lower()).strip()
new, dates = [], []
for exam, f in (('GATE', gate), ('JEST', jest), ('NET', net), ('TIFR', tifr), ('BARC', barc), ('JAM', jam), ('CUET', cuet)):
    seen = state['seen'].setdefault(exam, []); first = not data['ok'].get(exam)
    try: N, dd = f()
    except Exception as e:
        print(exam, 'could not be read:', type(e).__name__, str(e)[:120]); data['ok'][exam] = data['ok'].get(exam) or None
        dates += [x for x in data['dates'] if x['exam'] == exam and not x.get('hand')]; continue
    data['ok'][exam] = NOW.isoformat(timespec='minutes')
    old = {(x['what'],): x for x in data['dates'] if x['exam'] == exam}
    for x in dd:                                                        # a date that appeared or moved is news
        o = old.get((x['what'],))
        if o and x['date'] and x['date'] != o['date']: N.append((f"{x['what']}: {nice(x['date'])}" + (f", changed from {nice(o['date'])}" if o['date'] else ''), x['url']))
    dates += dd; got = []
    for s, u in N:
        k = norm(s)
        if not k or any(k == z or difflib.SequenceMatcher(None, k, z).ratio() > .93 for z in seen): continue
        seen.append(k); got.append((s, u))
    state['seen'][exam] = seen[-400:]
    if first: print(exam, 'first run:', len(got), 'notices noted'); continue
    if len(got) > 5: got = got[:4] + [(f'{len(got) - 4} more changes on the official {exam} page', hand['sites'][exam])]
    for s, u in got: new.append({'id': hashlib.sha1((exam + norm(s)).encode()).hexdigest()[:12], 'exam': exam, 'title': s[:240], 'url': u, 'on': TODAY})
    print(exam, len(got), 'new')
# a new version of our own app: older Android apps show it as a notification, at once and again after 3, 7 and 14 days (newer apps and the page skip ids that start with app-)
app = hand.get('app')
if app:
    age = (NOW.date() - D.date.fromisoformat(app['on'])).days
    hand['drop'] = hand.get('drop', []) + [a['id'] for a in data['alerts'] if a['id'].startswith('app-')]
    if age < 21: new.append({'id': f"app-v{app['v']}-{sum(age >= d for d in (3, 7, 14))}", 'exam': 'GATE', 'title': app['title'], 'url': 'https://amith153.github.io/jrf-physics/', 'on': TODAY})
ids = {a['id'] for a in new} | {a['id'] for a in hand['alerts']}
A = new + hand['alerts'] + [a for a in data['alerts'] if a['id'] not in ids and a['id'] not in hand.get('drop', [])]
data['alerts'] = sorted(A, key=lambda a: a['on'], reverse=True)[:60]
data['dates'] = sorted(dates + [dict(x, hand=True) for x in hand['dates']], key=lambda x: x['date'] or '9999')
data['sites'] = hand['sites']; data['checked'] = NOW.isoformat(timespec='minutes')
os.makedirs(OUT, exist_ok=True)
json.dump(data, open(OUT + '/alerts.json', 'w', encoding='utf8'), ensure_ascii=False, indent=1); json.dump(state, open(OUT + '/state.json', 'w', encoding='utf8'), ensure_ascii=False, indent=0)
print(len(data['alerts']), 'alerts,', len(data['dates']), 'dates')
if not any(v and v[:10] == TODAY for v in data['ok'].values()): sys.exit('no official page could be read today')
