"""Builds the "free sports channels" M3U used by the app's one-tap "Free sports channels" button.

Sources: the public iptv-org index (https://github.com/iptv-org/iptv), which lists channels
that broadcasters make freely available. Only free-to-air sports channels of Arab countries are
kept; known pay-TV brands are excluded. Every stream is tested; dead links are dropped.
Geo-blocked streams (that only work inside their own country) are kept in a separate group.

Usage: python3 build_free_sports.py <output.m3u>
"""
import concurrent.futures
import json
import re
import sys
import urllib.request

COUNTRIES = {
    "sa": "السعودية", "eg": "مصر", "ae": "الإمارات", "qa": "قطر", "kw": "الكويت", "bh": "البحرين",
    "om": "عُمان", "jo": "الأردن", "iq": "العراق", "ma": "المغرب", "dz": "الجزائر", "tn": "تونس",
    "ly": "ليبيا", "lb": "لبنان", "ps": "فلسطين", "sy": "سوريا", "ye": "اليمن", "sd": "السودان",
}
SPORT = re.compile(r"sport|alkass|al kass|koora|رياضي", re.I)
NOT_TV = re.compile(r"\bradio\b|\bfm\b", re.I)
# Pay-TV brands: never included.
PAID = re.compile(r"bein|\bssc\b|\btod\b|osn|starz|shahid|dazn|premium|ad sports prem|thmanyah", re.I)
# Third-party relays (not the broadcaster's own servers): excluded.
UNOFFICIAL_HOSTS = re.compile(r"andam\.uk|/ytlive/|youtube|ytb", re.I)
UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"


def fetch(url, headers=None, limit=None, timeout=20):
    req = urllib.request.Request(url, headers={"User-Agent": UA, **(headers or {})})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, (r.read(limit) if limit else r.read())


def parse_m3u(text):
    entries, attrs, name, opts = [], None, None, {}
    for line in text.splitlines():
        line = line.strip()
        if line.startswith("#EXTINF"):
            attrs = dict(re.findall(r'([\w-]+)="([^"]*)"', line))
            name = line.split(",", 1)[1].strip() if "," in line else ""
            opts = {}
        elif line.startswith("#EXTVLCOPT:"):
            k, _, v = line[11:].partition("=")
            opts[k.strip()] = v.strip()
        elif line and not line.startswith("#") and attrs is not None:
            entries.append({"attrs": attrs, "name": name, "url": line, "opts": opts})
            attrs = None
    return entries


def test(entry):
    headers = {}
    if "http-user-agent" in entry["opts"]:
        headers["User-Agent"] = entry["opts"]["http-user-agent"]
    if "http-referrer" in entry["opts"]:
        headers["Referer"] = entry["opts"]["http-referrer"]
    try:
        status, body = fetch(entry["url"], headers, limit=4096, timeout=15)
        ok = status == 200 and (body.lstrip().startswith(b"#EXTM3U") or body[:1] == b"\x47" or len(body) > 1000)
        return ok, f"HTTP {status}"
    except Exception as e:  # noqa: BLE001
        return False, type(e).__name__ + ": " + str(e)[:80]


def main(out_path):
    logos = {}
    try:
        _, data = fetch("https://iptv-org.github.io/api/logos.json", timeout=60)
        for item in json.loads(data):
            logos.setdefault(item.get("channel"), item.get("url"))
    except Exception as e:  # noqa: BLE001
        print("logos unavailable:", e)

    candidates = []
    for code, country in COUNTRIES.items():
        try:
            _, raw = fetch(f"https://raw.githubusercontent.com/iptv-org/iptv/master/streams/{code}.m3u", timeout=60)
        except Exception as e:  # noqa: BLE001
            print(f"{code}: playlist unavailable ({e})")
            continue
        for e in parse_m3u(raw.decode("utf-8", "replace")):
            if SPORT.search(e["name"]) and not PAID.search(e["name"]) and not NOT_TV.search(e["name"]) and not UNOFFICIAL_HOSTS.search(e["url"]):
                e["country"] = country
                candidates.append(e)

    with concurrent.futures.ThreadPoolExecutor(16) as pool:
        results = list(pool.map(test, candidates))

    working, geo = [], []
    for e, (ok, info) in zip(candidates, results):
        geo_blocked = "[Geo-blocked]" in e["name"]
        print(f"{'OK ' if ok else 'BAD'} {e['country']} | {e['name']} | {info}")
        if ok:
            working.append(e)
        elif geo_blocked:
            geo.append(e)

    def clean(name):
        return re.sub(r"\s*\[(Geo-blocked|Not 24/7)\]", "", name).strip()

    seen = set()
    lines = ["#EXTM3U"]
    for group, items in (("رياضية مجانية", working), ("رياضية مجانية (قد تعمل داخل بلدها فقط)", geo)):
        for e in items:
            key = (clean(e["name"]).lower(), e["url"])
            if key in seen:
                continue
            seen.add(key)
            tvg_id = e["attrs"].get("tvg-id", "")
            logo = logos.get(tvg_id.split("@")[0], "")
            lines.append(
                f'#EXTINF:-1 tvg-id="{tvg_id}" tvg-logo="{logo}" group-title="{group} - {e["country"]}",{clean(e["name"])}'
            )
            for k, v in e["opts"].items():
                lines.append(f"#EXTVLCOPT:{k}={v}")
            lines.append(e["url"])

    with open(out_path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"candidates={len(candidates)} working={len(working)} geo_blocked_kept={len(geo)} written={len(seen)}")
    if not seen:
        sys.exit("No working channel found: keeping the previously published list.")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "free_sports.m3u")
