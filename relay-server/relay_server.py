#!/usr/bin/env python3
"""
YoruPQ Zero-Knowledge WebSocket Relay Server
Zero external dependencies (Python 3.9+ standard library only).

Routes REGISTER, PEERS_LIST, HANDSHAKE_INIT, and CHAT_MESSAGE envelopes
without ever seeing private keys or plaintext messages.
"""

import argparse
import asyncio
import base64
import hashlib
import json
import os
import struct
import time
from typing import Dict, Optional, Tuple

WS_MAGIC = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"


class PeerConnection:
    def __init__(self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter):
        self.reader = reader
        self.writer = writer
        self.peer_id: Optional[str] = None
        self.bundle: Optional[dict] = None
        self.write_lock = asyncio.Lock()

    async def send_text(self, text: str) -> None:
        data = text.encode("utf-8")
        header = bytearray()
        header.append(0x81)  # FIN + Text frame
        length = len(data)
        if length < 126:
            header.append(length)
        elif length < 65536:
            header.append(126)
            header.extend(struct.pack("!H", length))
        else:
            header.append(127)
            header.extend(struct.pack("!Q", length))

        async with self.write_lock:
            self.writer.write(bytes(header) + data)
            await self.writer.drain()

    async def send_pong(self, payload: bytes) -> None:
        header = bytearray([0x8A, len(payload)])
        async with self.write_lock:
            self.writer.write(bytes(header) + payload)
            await self.writer.drain()


class RelayServer:
    def __init__(self) -> None:
        self.peers: Dict[str, PeerConnection] = {}

    async def broadcast_peers_list(self) -> None:
        bundles = [p.bundle for p in self.peers.values() if p.bundle is not None]
        envelope = json.dumps({
            "type": "PEERS_LIST",
            "senderId": "relay",
            "recipientId": "*",
            "payload": json.dumps(bundles),
            "timestamp": int(time.time() * 1000),
        })
        for peer in list(self.peers.values()):
            try:
                await peer.send_text(envelope)
            except Exception:
                pass

    async def handle_client(self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
        conn = PeerConnection(reader, writer)
        try:
            if not await self._perform_handshake(reader, writer):
                writer.close()
                return

            while True:
                frame = await self._read_frame(reader)
                if frame is None:
                    break
                opcode, payload = frame

                if opcode == 0x8:  # Close
                    break
                elif opcode == 0x9:  # Ping
                    await conn.send_pong(payload)
                    continue
                elif opcode != 0x1:  # Only handle text frames
                    continue

                await self._handle_message(conn, payload.decode("utf-8"))
        except (asyncio.IncompleteReadError, ConnectionResetError, BrokenPipeError):
            pass
        finally:
            if conn.peer_id and self.peers.get(conn.peer_id) is conn:
                del self.peers[conn.peer_id]
                print(f"[-] Peer disconnected: {conn.peer_id}")
                await self.broadcast_peers_list()
            try:
                writer.close()
                await writer.wait_closed()
            except Exception:
                pass

    async def _handle_message(self, conn: PeerConnection, raw: str) -> None:
        try:
            env = json.loads(raw)
        except json.JSONDecodeError:
            return

        msg_type = env.get("type")
        sender_id = env.get("senderId", "")

        if msg_type == "REGISTER":
            try:
                bundle = json.loads(env.get("payload", "{}"))
            except json.JSONDecodeError:
                return
            peer_id = bundle.get("peerId") or sender_id
            if not peer_id:
                return
            conn.peer_id = peer_id
            conn.bundle = bundle
            self.peers[peer_id] = conn
            print(f"[+] Peer registered: {bundle.get('displayName', '?')} ({peer_id})")
            await self.broadcast_peers_list()

        elif msg_type in ("HANDSHAKE_INIT", "CHAT_MESSAGE"):
            recipient_id = env.get("recipientId", "")
            target = self.peers.get(recipient_id)
            if target is not None:
                await target.send_text(raw)
            else:
                err = json.dumps({
                    "type": "ERROR",
                    "senderId": "relay",
                    "recipientId": sender_id,
                    "payload": f"Peer {recipient_id} is offline or not registered",
                    "timestamp": int(time.time() * 1000),
                })
                await conn.send_text(err)

    async def _perform_handshake(
        self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter
    ) -> bool:
        raw_headers = await reader.readuntil(b"\r\n\r\n")
        lines = raw_headers.decode("utf-8", errors="ignore").split("\r\n")
        headers = {}
        for line in lines[1:]:
            if ":" in line:
                k, v = line.split(":", 1)
                headers[k.strip().lower()] = v.strip()

        ws_key = headers.get("sec-websocket-key")
        if not ws_key:
            writer.write(b"HTTP/1.1 400 Bad Request\r\n\r\n")
            await writer.drain()
            return False

        accept = base64.b64encode(
            hashlib.sha1((ws_key + WS_MAGIC).encode("utf-8")).digest()
        ).decode("ascii")

        response = (
            "HTTP/1.1 101 Switching Protocols\r\n"
            "Upgrade: websocket\r\n"
            "Connection: Upgrade\r\n"
            f"Sec-WebSocket-Accept: {accept}\r\n\r\n"
        )
        writer.write(response.encode("ascii"))
        await writer.drain()
        return True

    async def _read_frame(self, reader: asyncio.StreamReader) -> Optional[Tuple[int, bytes]]:
        b1, b2 = await reader.readexactly(2)
        opcode = b1 & 0x0F
        masked = (b2 & 0x80) != 0
        length = b2 & 0x7F

        if length == 126:
            length = struct.unpack("!H", await reader.readexactly(2))[0]
        elif length == 127:
            length = struct.unpack("!Q", await reader.readexactly(8))[0]

        if length > 4 * 1024 * 1024:
            return None

        mask_key = await reader.readexactly(4) if masked else b""
        payload = bytearray(await reader.readexactly(length))
        if masked:
            for i in range(length):
                payload[i] ^= mask_key[i % 4]

        return opcode, bytes(payload)


async def main() -> None:
    parser = argparse.ArgumentParser(description="YoruPQ WebSocket Relay Server")
    parser.add_argument("--host", default="0.0.0.0", help="Bind address (default: 0.0.0.0)")
    parser.add_argument(
        "--port",
        type=int,
        default=int(os.environ.get("PORT", 8765)),
        help="Listen port (default: 8765 or $PORT)",
    )
    args = parser.parse_args()

    relay = RelayServer()
    server = await asyncio.start_server(relay.handle_client, args.host, args.port)
    print(f"YoruPQ WebSocket relay listening on ws://{args.host}:{args.port}")
    async with server:
        await server.serve_forever()


if __name__ == "__main__":
    asyncio.run(main())
