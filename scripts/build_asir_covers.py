import json, re, sys, time, urllib.request, urllib.parse, concurrent.futures

UA = {'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36', 'Accept': 'text/html'}

def fetch(url, cookie=None):
    h = dict(UA)
    if cookie: h['Cookie'] = cookie
    req = urllib.request.Request(url, headers=h)
    with urllib.request.urlopen(req, timeout=10) as r:
        return r.read().decode('utf-8', 'replace')

CK_RE = re.compile(r'AserElKotb=([a-f0-9]{16,})')
CARD_RE = re.compile(r'href="https://www\.aseeralkotb\.com/ar/books/([^"]+)"[^>]*>([\s\S]*?)</a>')
IMG_RE = re.compile(r'(https://cdn\.aseeralkotb\.com/storage/media/[^\s"]+?\.(?:webp|jpg|jpeg|png))')

def normar(s):
    s = re.sub(r'[ً-ٰٟـ]', '', s)
    s = re.sub(r'[أإآٱ]', 'ا', s).replace('ى', 'ي').replace('ؤ', 'و').replace('ة', 'ه')
    s = re.sub(r'[^\w ]', ' ', s, flags=re.UNICODE)
    return re.sub(r'\s+', ' ', s).strip()

class Asir:
    def __init__(self): self.cookie = None
    def search(self, title):
        url = 'https://www.aseeralkotb.com/ar/search?q=' + urllib.parse.quote(title)
        try:
            html = fetch(url, self.cookie)
            if len(html) < 10000:
                m = CK_RE.search(html)
                if not m: return None
                self.cookie = 'AserElKotb=' + m.group(1)
                html = fetch(url, self.cookie)
                if len(html) < 10000: return None
        except Exception:
            self.cookie = None
            return None
        words = [w for w in normar(title).split() if len(w) >= 2]
        if not words: return None
        for slug, inner in CARD_RE.findall(html):
            img = IMG_RE.search(inner)
            if not img: continue
            hay = normar(urllib.parse.unquote(slug) + ' ' + urllib.parse.unquote(img.group(1)))
            if all(w in hay for w in words):
                return img.group(1)
        return None

def main():
    books = json.load(open('/tmp/rawy-books.json', encoding='utf-8'))
    try:
        out = json.load(open('/tmp/asir-covers.json', encoding='utf-8'))
    except Exception:
        out = {}
    todo = [b for b in books if str(b['id']) not in out]
    print('todo:', len(todo), flush=True)
    asir = Asir()
    # featured first
    todo.sort(key=lambda b: (not b.get('featured'), b.get('created_at', '')))
    deadline = time.time() + 480  # 8 min budget
    lock = __import__('threading').Lock()
    def work(b):
        with lock: c = asir  # serialize to share cookie
        cov = asir.search(b['title'])
        return str(b['id']), cov
    done = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as ex:
        futs = {}
        for b in todo:
            if time.time() > deadline: break
            futs[ex.submit(work, b)] = b
        for f in concurrent.futures.as_completed(futs):
            bid, cov = f.result()
            out[bid] = cov
            done += 1
            if done % 25 == 0:
                json.dump(out, open('/tmp/asir-covers.json', 'w', encoding='utf-8'), ensure_ascii=False)
                print('done', done, 'of', len(todo), flush=True)
    json.dump(out, open('/tmp/asir-covers.json', 'w', encoding='utf-8'), ensure_ascii=False)
    found = sum(1 for v in out.values() if v)
    print('finished chunk. total mapped:', len(out), 'with covers:', found, flush=True)

main()
