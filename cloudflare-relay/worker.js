import { DurableObject } from "cloudflare:workers";

export class RelayRoom extends DurableObject {
  async fetch(request) {
    if (request.headers.get("Upgrade") !== "websocket") {
      return new Response("YoruPQ WebSocket Relay", { status: 200 });
    }
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    this.ctx.acceptWebSocket(server);
    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws, message) {
    if (typeof message !== "string") return;
    let env;
    try {
      env = JSON.parse(message);
    } catch {
      return;
    }

    if (env.type === "REGISTER") {
      let bundle;
      try {
        bundle = JSON.parse(env.payload || "{}");
      } catch {
        return;
      }
      const peerId = bundle.peerId || env.senderId;
      if (!peerId) return;
      ws.serializeAttachment({ peerId, bundle });
      this.broadcastPeersList();
    } else if (env.type === "HANDSHAKE_INIT" || env.type === "CHAT_MESSAGE") {
      const target = this.ctx
        .getWebSockets()
        .find((sock) => sock.deserializeAttachment()?.peerId === env.recipientId);

      if (target) {
        target.send(message);
      } else {
        ws.send(
          JSON.stringify({
            type: "ERROR",
            senderId: "relay",
            recipientId: env.senderId || "",
            payload: `Peer ${env.recipientId} is offline or not registered`,
            timestamp: Date.now(),
          })
        );
      }
    }
  }

  async webSocketClose(ws) {
    ws.close();
    this.broadcastPeersList();
  }

  async webSocketError(ws) {
    ws.close();
    this.broadcastPeersList();
  }

  broadcastPeersList() {
    const sockets = this.ctx.getWebSockets();
    const bundles = sockets
      .map((s) => s.deserializeAttachment()?.bundle)
      .filter(Boolean);

    const frame = JSON.stringify({
      type: "PEERS_LIST",
      senderId: "relay",
      recipientId: "*",
      payload: JSON.stringify(bundles),
      timestamp: Date.now(),
    });

    for (const sock of sockets) {
      try {
        sock.send(frame);
      } catch {}
    }
  }
}

export default {
  async fetch(request, env) {
    const id = env.RELAY_ROOM.idFromName("global-relay");
    return env.RELAY_ROOM.get(id).fetch(request);
  },
};
