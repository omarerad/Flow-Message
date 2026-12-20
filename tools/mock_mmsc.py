"""Loopback-only MMS lab. Python 3.10+, no request logging or persistent storage."""
import socket
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from xml.etree import ElementTree

ASSETS = Path(__file__).resolve().parents[1] / "android/app/src/androidTest/assets/mms"
MIME = "application/vnd.wap.mms-message"


def check(ok):
    if not ok:
        raise ValueError("invalid wire format")


class Cursor:
    def __init__(self, data):
        self.data = data
        self.i = 0

    def take(self, n):
        self.i += n
        check(self.i <= len(self.data))
        return self.data[self.i-n:self.i]

    def expect(self, data):
        check(self.take(len(data)) == data)

    def uint(self):
        n = 0
        for _ in range(5):
            b = self.take(1)[0]
            n = n * 128 + (b & 127)
            if b < 128:
                return n
        raise ValueError()

    def field(self):
        n = self.take(1)[0]
        check(n <= 31)
        return self.take(self.uint() if n == 31 else n)

    def string(self):
        return self.take(self.data.index(0, self.i) - self.i + 1)[:-1]

    def encoded(self):
        value = self.field()
        check(value.startswith(b"\xea") and value.endswith(b"\0"))
        return value[1:-1].removeprefix(b"\x7f").decode()


def validate(data):
    """Independent WSP reader for Flow's Send.req profile, including SMIL links."""
    p = Cursor(data)
    p.expect(b"\x8c\x80\x98")
    tx = p.string()
    check(0 < len(tx) <= 64)
    p.expect(b"\x8d\x92\x85")
    check(1 <= len(p.field()) <= 8)
    p.expect(b"\x89\x01\x81")
    addresses = []
    while data[p.i] == 0x97:
        p.take(1)
        addr = p.encoded()
        check(addr.removesuffix("/TYPE=PLMN").lstrip("+").isdigit() and addr.endswith("/TYPE=PLMN")
              or "@" in addr and "/" not in addr)
        addresses.append(addr)
    check(addresses)
    subject = None
    if data[p.i] == 0x96:
        p.take(1)
        subject = p.encoded()
    p.expect(bytes.fromhex("8a808f8186"))
    check(p.take(1) in (b"\x80", b"\x81"))
    p.expect(bytes.fromhex("908184"))
    check(p.field() == b"\xb3\x89application/smil\0\x8a<smil>\0")
    parts = {}
    ids = set()
    for i in range(p.uint()):
        hlen, size = p.uint(), p.uint()
        h = Cursor(p.take(hlen))
        ct = Cursor(h.field())
        mime = {0x83: b"text/plain", 0x9e: b"image/jpeg", 0xa0: b"image/png"}.get(ct.data[0])
        if mime:
            ct.take(1)
        else:
            mime = ct.string()
        if mime in (b"text/plain", b"application/smil"):
            ct.expect(b"\x81\xea")
        ct.expect(b"\x85")
        name = ct.string()
        h.expect(b'\xc0"')
        cid = h.string()
        check(cid.startswith(b"<") and cid.endswith(b">") and cid not in ids)
        ids.add(cid)
        h.expect(b"\x8e")
        check(name == h.string() and h.i == hlen and ct.i == len(ct.data))
        payload = p.take(size)
        if i == 0:
            check(cid == b"<smil>" and mime == b"application/smil" and b"<!" not in payload)
            body = ElementTree.fromstring(payload).find("body")
            check(body is not None)
        else:
            check(name.decode() not in parts and payload)
            parts[name.decode()] = mime
            fixture = {b"image/png": "image.png", b"audio/mpeg": "audio.mp3", b"video/mp4": "video.mp4"}.get(mime)
            if fixture:
                check(payload == (ASSETS / fixture).read_bytes())
    check(ids and p.i == len(data))
    links = {node.attrib["src"]: node.tag for node in body.findall("par/*")}
    tags = {b"image": "img", b"text": "text", b"video": "video", b"audio": "audio"}
    check(links == {name: tags.get(t.split(b"/")[0], "ref") for name, t in parts.items()})
    return tx, len(addresses), subject, len(parts)


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def respond(self, status, data=b""):
        self.send_response(status)
        self.send_header("Content-Type", MIME)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_POST(self):
        self.connection.settimeout(5)
        try:
            size = int(self.headers["Content-Length"])
            if size > 8 * 1024 * 1024:
                return self.respond(413)
            check(size > 0 and self.headers.get_content_type() == MIME)
            tx, count, subject, parts = validate(self.rfile.read(size))
            if self.path == "/group":
                check(count == 2 and parts == 4 and subject == "✓ lab")
            if self.path == "/subject":
                check(parts == 0 and subject == "✓ lab")
        except Exception:
            return self.respond(400)
        if self.path == "/disconnect":
            self.connection.shutdown(socket.SHUT_RDWR)
            return
        if self.path == "/timeout":
            time.sleep(5)
            return
        if self.path == "/large":
            return self.respond(413)
        if self.path == "/invalid":
            return self.respond(200, b"\x8c\x81")
        if self.path == "/wrong":
            tx = b"other"
        status = b"\x83" if self.path == "/reject" else b"\x80\x8blab-id\0"
        self.respond(200, b"\x8c\x81\x98" + tx + b"\0\x8d\x92\x92" + status)

    def do_GET(self):
        if self.path == "/invalid":
            return self.respond(200, b"invalid")
        self.respond(200, (ASSETS / "retrieve.pdu").read_bytes())


if __name__ == "__main__":
    ThreadingHTTPServer(("127.0.0.1", 8765), Handler).serve_forever()
