package com.jwebmp.core.base.angular.typescript;

import com.guicedee.client.IGuiceContext;
import com.guicedee.vertx.spi.VertXPreStartup;
import com.jwebmp.core.base.ajax.AjaxCall;
import com.jwebmp.core.base.ajax.AjaxResponse;
import com.jwebmp.core.base.angular.implementations.AngularTSSiteBinder;
import com.jwebmp.core.events.click.ClickAdapter;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Future;
import io.vertx.core.http.HttpServerOptions;
import io.vertx.core.http.WebSocket;
import io.vertx.core.http.WebSocketConnectOptions;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StompAjaxRoundTripTest {
    private static final int TIMEOUT_SECONDS = 10;
    private static final String GUID = "ajax-round-trip";
    private static final String STORAGE_DESTINATION = "/toStomp/" + GUID + ".SessionStorage";

    @Test
    void dispatchesAjaxAndReturnsRequestSpecificSessionStorage() throws Exception {
        IGuiceContext.instance().inject();
        var vertx = VertXPreStartup.getVertx();
        var binder = new AngularTSSiteBinder(vertx);
        var router = Router.router(vertx);
        binder.configureStomp(router, List.of());

        var server = await(vertx.createHttpServer(binder.builder(new HttpServerOptions()))
                .requestHandler(router).listen(0, "127.0.0.1"));
        var client = vertx.createWebSocketClient();
        try {
            var socket = await(client.connect(new WebSocketConnectOptions()
                    .setHost("127.0.0.1").setPort(server.actualPort()).setURI("/eventbus")
                    .setSubProtocols(List.of("v12.stomp"))));
            var inbox = new LinkedBlockingQueue<String>();
            socket.textMessageHandler(inbox::add);

            send(socket, "CONNECT\naccept-version:1.2\nhost:127.0.0.1\nheart-beat:0,0\n\n");
            assertTrue(receive(inbox).startsWith("CONNECTED\n"));
            send(socket, "SUBSCRIBE\nid:session-storage\nack:auto\nreceipt:session-storage\ndestination:"
                    + STORAGE_DESTINATION + "\n\n");
            assertTrue(receive(inbox).contains("receipt-id:session-storage"));

            sendAjax(socket, new JsonObject().put("quantity", "2"));
            assertStorageReply(inbox, "accepted:2");

            sendAjax(socket, new JsonObject());
            assertStorageReply(inbox, "missing");
        } finally {
            try {
                await(client.close());
            } finally {
                await(server.close());
            }
        }
    }

    private static void sendAjax(WebSocket socket, JsonObject parameters) throws Exception {
        var data = new JsonObject().put("guid", GUID).put("eventType", "onClick")
                .put("eventClass", RoundTripClick.class.getName()).put("parameters", parameters);
        var message = new JsonObject().put("action", "ajax").put("data", data);
        send(socket, "SEND\ndestination:/toBus/incoming\ncontent-type:application/json\n\n" + message.encode());
    }

    private static void assertStorageReply(LinkedBlockingQueue<String> inbox, String expected)
            throws InterruptedException {
        String frame = receive(inbox);
        assertTrue(frame.startsWith("MESSAGE\n"), frame);
        assertTrue(frame.contains("destination:" + STORAGE_DESTINATION + "\n"), frame);
        int separator = frame.indexOf("\n\n");
        int terminator = frame.indexOf('\0');
        assertTrue(separator >= 0 && terminator >= separator + 2, frame);
        var body = new JsonObject(frame.substring(separator + 2, terminator));
        assertEquals(expected, body.getString("qualification-result"));
    }

    private static String receive(LinkedBlockingQueue<String> inbox) throws InterruptedException {
        String frame = inbox.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(frame, "Expected a STOMP frame before the deadline");
        return frame;
    }

    private static void send(WebSocket socket, String frame) throws Exception {
        await(socket.writeTextMessage(frame + '\0'));
    }

    private static <T> T await(Future<T> future) throws Exception {
        return future.toCompletionStage().toCompletableFuture().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    public static class RoundTripClick extends ClickAdapter<RoundTripClick> {
        @Override
        public Uni<Void> onClick(AjaxCall<?> call, AjaxResponse<?> response) {
            String quantity = call.getParameters().get("quantity");
            String result = quantity == null ? "missing" : "accepted:" + quantity;
            response.getSessionStorage().put("qualification-result", result);
            return Uni.createFrom().voidItem();
        }
    }
}
