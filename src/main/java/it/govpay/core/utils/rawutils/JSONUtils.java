package it.govpay.core.utils.rawutils;

import java.io.InputStream;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Classe di compatibilita' per i template FreeMarker scritti per GovPay 3.x (issue #43).
 * <p>
 * I template delle trasformazioni dei tipi pendenza richiamano le classi Java per nome completo,
 * per esempio {@code class["it.govpay.core.utils.rawutils.JSONUtils"].getInstance()}: la classe deve
 * esistere nel classpath con lo stesso package. Nel core estende la stessa base di
 * {@code org.openspcoop2.utils.json.JSONUtils}, quindi ne ha la stessa interfaccia: qui delega alla
 * classe di compatibilita' gia' presente per quella.
 */
public class JSONUtils {

    private static final JSONUtils instance = new JSONUtils(org.openspcoop2.utils.json.JSONUtils.getInstance());
    private static final JSONUtils instancePretty = new JSONUtils(org.openspcoop2.utils.json.JSONUtils.getInstance(true));

    private final org.openspcoop2.utils.json.JSONUtils delegate;

    private JSONUtils(org.openspcoop2.utils.json.JSONUtils delegate) {
        this.delegate = delegate;
    }

    public static JSONUtils getInstance() {
        return instance;
    }

    public static JSONUtils getInstance(boolean prettyPrint) {
        return prettyPrint ? instancePretty : instance;
    }

    public JsonNode getAsNode(String jsonString) {
        return delegate.getAsNode(jsonString);
    }

    public JsonNode getAsNode(byte[] jsonBytes) {
        return delegate.getAsNode(jsonBytes);
    }

    public JsonNode getAsNode(InputStream jsonStream) {
        return delegate.getAsNode(jsonStream);
    }

    public <T> T getAsObject(String jsonString, Class<T> clazz) {
        return delegate.getAsObject(jsonString, clazz);
    }

    public <T> T getAsObject(byte[] jsonBytes, Class<T> clazz) {
        return delegate.getAsObject(jsonBytes, clazz);
    }

    public ObjectNode newObjectNode() {
        return delegate.newObjectNode();
    }

    public ArrayNode newArrayNode() {
        return delegate.newArrayNode();
    }

    public String toString(JsonNode node) {
        return delegate.toString(node);
    }

    public byte[] toByteArray(JsonNode node) {
        return delegate.toByteArray(node);
    }

    public boolean isJson(String jsonString) {
        return delegate.isJson(jsonString);
    }

    public boolean isJson(byte[] jsonBytes) {
        return delegate.isJson(jsonBytes);
    }

    public ObjectMapper getObjectMapper() {
        return delegate.getObjectMapper();
    }
}
