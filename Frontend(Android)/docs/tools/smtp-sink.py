"""Server SMTP sederhana untuk menguji pengiriman email tanpa kredensial asli.

Menjalankan: python docs/tools/smtp-sink.py [port]
Setiap pesan yang masuk dicetak ke layar dan ditambahkan ke docs/tools/_smtp_inbox.txt
"""
import socketserver
import sys
import time

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 2525
OUT = "docs/tools/_smtp_inbox.txt"


class Handler(socketserver.StreamRequestHandler):
    def handle(self):
        self.wfile.write(b"220 sink ready\r\n")
        data_mode = False
        message = []
        while True:
            line = self.rfile.readline()
            if not line:
                break
            text = line.decode("utf-8", "replace").rstrip("\r\n")

            if data_mode:
                if text == ".":
                    data_mode = False
                    body = "\n".join(message)
                    header = "=" * 60
                    stamp = time.strftime("%H:%M:%S")
                    with open(OUT, "a", encoding="utf-8") as fh:
                        fh.write("%s\n[%s] pesan diterima\n%s\n\n" % (header, stamp, body))
                    print("%s\n[%s] EMAIL DITERIMA\n%s\n" % (header, stamp, body[:1200]))
                    message = []
                    self.wfile.write(b"250 OK queued\r\n")
                else:
                    message.append(text)
                continue

            upper = text.upper()
            if upper.startswith("EHLO"):
                self.wfile.write(b"250-sink\r\n250 8BITMIME\r\n")
            elif upper.startswith("HELO"):
                self.wfile.write(b"250 sink\r\n")
            elif upper.startswith("MAIL FROM"):
                self.wfile.write(b"250 OK\r\n")
            elif upper.startswith("RCPT TO"):
                self.wfile.write(b"250 OK\r\n")
            elif upper == "DATA":
                data_mode = True
                self.wfile.write(b"354 mulai kirim data\r\n")
            elif upper == "QUIT":
                self.wfile.write(b"221 bye\r\n")
                break
            elif upper == "RSET":
                self.wfile.write(b"250 OK\r\n")
            else:
                self.wfile.write(b"250 OK\r\n")


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True


if __name__ == "__main__":
    print("sink SMTP mendengarkan di 127.0.0.1:%d" % PORT)
    with Server(("127.0.0.1", PORT), Handler) as srv:
        srv.serve_forever()
