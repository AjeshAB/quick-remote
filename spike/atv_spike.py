#!/usr/bin/env python3
"""
Phase A spike: Android TV Remote v2 against a real TV, before any app code.

  pair:  TLS to port 6467, pairing request / options / configuration; the TV shows a 6-character code.
         The code is read from a file (--code-file), so it can be typed in from elsewhere; then the secret.
  key:   TLS to port 6466 with the same client certificate; answer configure / set-active / pings,
         send one key (short press), keep answering pings for a few seconds.

Only the standard library and the openssl command are used. The client certificate and key live in --dir.
Run with python3 -I.
"""
import argparse, hashlib, os, socket, ssl, subprocess, sys, time

# ---------- minimal protobuf ----------

def varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)

def field_varint(num, value):
    return varint(num << 3 | 0) + varint(value)

def field_bytes(num, data):
    if isinstance(data, str):
        data = data.encode()
    return varint(num << 3 | 2) + varint(len(data)) + data

def read_varint(buf, i):
    shift = n = 0
    while True:
        b = buf[i]; i += 1
        n |= (b & 0x7F) << shift
        if not b & 0x80:
            return n, i
        shift += 7

def parse(buf):
    """Message -> {field: [values]}; length-delimited values stay bytes."""
    out, i = {}, 0
    while i < len(buf):
        key, i = read_varint(buf, i)
        num, wt = key >> 3, key & 7
        if wt == 0:
            v, i = read_varint(buf, i)
        elif wt == 2:
            ln, i = read_varint(buf, i)
            v = bytes(buf[i:i + ln]); i += ln
        elif wt == 5:
            v = buf[i:i + 4]; i += 4
        elif wt == 1:
            v = buf[i:i + 8]; i += 8
        else:
            raise ValueError(f"wire type {wt}")
        out.setdefault(num, []).append(v)
    return out

# ---------- framing: varint length, then the message ----------

def send(sock, msg):
    sock.sendall(varint(len(msg)) + msg)

def recv(sock):
    n = shift = 0
    while True:
        b = sock.recv(1)
        if not b:
            raise ConnectionError("closed")
        n |= (b[0] & 0x7F) << shift
        if not b[0] & 0x80:
            break
        shift += 7
    data = b""
    while len(data) < n:
        chunk = sock.recv(n - len(data))
        if not chunk:
            raise ConnectionError("closed")
        data += chunk
    return data

# ---------- TLS ----------

def ensure_cert(d):
    cert, key = os.path.join(d, "client.pem"), os.path.join(d, "client.key")
    if not os.path.exists(cert):
        subprocess.run(["openssl", "req", "-x509", "-newkey", "rsa:2048", "-keyout", key, "-out", cert,
                        "-days", "3650", "-nodes", "-subj", "/CN=widgetremote"], check=True, capture_output=True)
    return cert, key

def tls(host, port, cert, key):
    ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_CLIENT)
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE  # the TV's certificate is self-signed; the app will pin it at pairing
    ctx.load_cert_chain(cert, key)
    s = ctx.wrap_socket(socket.create_connection((host, port), timeout=10))
    return s

def modulus_exponent(pem_or_der, der=False):
    args = ["openssl", "x509", "-noout", "-modulus"] + (["-inform", "der"] if der else [])
    out = subprocess.run(args, input=pem_or_der, capture_output=True, check=True).stdout.decode()
    n = out.strip().split("=", 1)[1]
    text = subprocess.run(["openssl", "x509", "-noout", "-text"] + (["-inform", "der"] if der else []),
                          input=pem_or_der, capture_output=True, check=True).stdout.decode()
    e = int(text.split("Exponent:")[1].split()[0])
    return bytes.fromhex(n), bytes.fromhex(f"0{e:X}" if len(f"{e:X}") % 2 else f"{e:X}")

# ---------- pairing (port 6467) ----------

HEX, ROLE_INPUT, OK = 3, 1, 200

def outer(**fields):
    msg = field_varint(1, 2) + field_varint(2, OK)  # protocol_version 2, status OK
    for num, body in fields.items():
        msg += field_bytes(int(num[1:]), body)
    return msg

def encoding():
    return field_varint(1, HEX) + field_varint(2, 6)

def expect(sock, field, label):
    m = parse(recv(sock))
    status = m.get(2, [0])[0]
    print(f"  <- {label}: status {status}, fields {sorted(m)}")
    if status != OK or field not in m:
        sys.exit(f"pairing stopped at {label} (status {status})")
    return m

def pair(host, d, code_file):
    cert, key = ensure_cert(d)
    s = tls(host, 6467, cert, key)
    server_der = s.getpeercert(binary_form=True)
    print("TLS to 6467 up")
    send(s, outer(f10=field_bytes(1, "widgetremote") + field_bytes(2, "WidgetRemote spike")))
    expect(s, 11, "pairing request ack")
    send(s, outer(f20=field_bytes(1, encoding()) + field_varint(3, ROLE_INPUT)))
    expect(s, 20, "options")
    send(s, outer(f30=field_bytes(1, encoding()) + field_varint(2, ROLE_INPUT)))
    expect(s, 31, "configuration ack")
    print(f"The TV shows a code now. Waiting for it in {code_file} …", flush=True)
    code = None
    for _ in range(600):
        if os.path.exists(code_file):
            code = open(code_file).read().strip().upper()
            if len(code) == 6:
                break
        time.sleep(0.5)
    if not code:
        sys.exit("no code")
    cn, ce = modulus_exponent(open(cert, "rb").read())
    sn, se = modulus_exponent(server_der, der=True)
    secret = hashlib.sha256(cn + ce + sn + se + bytes.fromhex(code[2:])).digest()
    if secret[0] != int(code[:2], 16):
        sys.exit(f"code {code} doesn't match (first byte {secret[0]:02X}); check it")
    send(s, outer(f40=field_bytes(1, secret)))
    expect(s, 41, "secret ack")
    print("PAIRED")
    s.close()

# ---------- control (port 6466) ----------

KEYS = {"UP": 19, "DOWN": 20, "LEFT": 21, "RIGHT": 22, "OK": 23, "BACK": 4, "HOME": 3,
        "VOL_UP": 24, "VOL_DOWN": 25, "MUTE": 164, "PLAY_PAUSE": 85, "POWER": 26}
FEATURES = 1 | 2 | 4 | 32 | 64 | 512  # ping, key, ime, power, volume, app link

def control(host, d, key, linger):
    cert, keyfile = ensure_cert(d)
    s = tls(host, 6466, cert, keyfile)
    print("TLS to 6466 up")
    sent, deadline = False, None
    while True:
        if deadline and time.time() > deadline:
            break
        s.settimeout(1 if deadline else 10)
        try:
            m = parse(recv(s))
        except socket.timeout:
            continue
        if 1 in m:  # remote_configure
            info = parse(m[1][0])
            print(f"  <- configure: features {info.get(1)}")
            device = (field_bytes(1, "WidgetRemote") + field_bytes(2, "WidgetRemote") + field_varint(3, 1)
                      + field_bytes(4, "1") + field_bytes(5, "com.widgetremote") + field_bytes(6, "0.1.0"))
            send(s, field_bytes(1, field_varint(1, FEATURES) + field_bytes(2, device)))
        elif 2 in m:  # remote_set_active
            print("  <- set active")
            send(s, field_bytes(2, field_varint(1, FEATURES)))
            if not sent:
                send(s, field_bytes(10, field_varint(1, KEYS[key]) + field_varint(2, 3)))  # SHORT press
                print(f"  -> key {key} ({KEYS[key]})")
                sent, deadline = True, time.time() + linger
        elif 8 in m:  # ping request
            val = parse(m[8][0]).get(1, [0])[0]
            send(s, field_bytes(9, field_varint(1, val)))
            print(f"  <- ping {val} -> pong")
        else:
            summary = {k: (parse(v[0]) if isinstance(v[0], bytes) and v[0] else v) for k, v in m.items()}
            print(f"  <- {sorted(m)}: {summary}")
    print("DONE")
    s.close()

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("mode", choices=["pair", "key"])
    ap.add_argument("--host", required=True)
    ap.add_argument("--dir", required=True, help="where the client certificate is kept")
    ap.add_argument("--code-file")
    ap.add_argument("--key", default="RIGHT")
    ap.add_argument("--linger", type=float, default=6)
    a = ap.parse_args()
    if a.mode == "pair":
        pair(a.host, a.dir, a.code_file)
    else:
        control(a.host, a.dir, a.key, a.linger)
