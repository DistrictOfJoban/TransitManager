package com.lx862.mtrtm.servlet;

import com.lx862.mtrtm.TransitManager;
import org.mtr.core.serializer.JsonReader;
import org.mtr.core.servlet.ServletBase;
import org.mtr.core.simulation.Simulator;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectAVLTreeMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;

import java.util.function.Consumer;

public abstract class CachingServlet extends ServletBase {
    private static final int CACHE_EXPIRE_MS = 1000;
    private final Object2ObjectOpenHashMap<String, CacheEntry> responseCache = new Object2ObjectOpenHashMap<>();

    protected CachingServlet(ObjectImmutableList<Simulator> simulators) {
        super(simulators);
    }

    @Override
    protected void getContent(String endpoint, String content, Object2ObjectAVLTreeMap<String, String> parameters, JsonReader jsonReader, Simulator simulator, Consumer<JsonObject> sendResponse) {
        String cacheKey = endpoint + "_" + content + "_" + String.join(",", parameters.entrySet().stream().map(e -> e.getKey() + "/" + e.getValue()).toList());
        CacheEntry cacheEntry = responseCache.get(cacheKey);
        if(cacheEntry != null && !cacheEntry.expired()) {
            sendResponse.accept(cacheEntry.data());
            return;
        }

        try {
            onQuery(endpoint, content, parameters, jsonReader, simulator, (responseObj) -> {
                responseCache.put(cacheKey, new CacheEntry(responseObj, System.currentTimeMillis()));
                sendResponse.accept(responseObj);
            });
        } catch (Exception e) {
            TransitManager.LOGGER.error("Error responding to web request " + cacheKey + "!", e);
            JsonObject errorObject = new JsonObject();
            errorObject.addProperty("error", "Internal Server Error.");
            sendResponse.accept(errorObject);
        }
    }

    protected abstract void onQuery(String endpoint, String content, Object2ObjectAVLTreeMap<String, String> parameters, JsonReader jsonReader, Simulator simulator, Consumer<JsonObject> sendResponse);

    public record CacheEntry(JsonObject data, long creationTime) {
        public boolean expired() {
            return System.currentTimeMillis() > creationTime + CACHE_EXPIRE_MS;
        }
    }
}
