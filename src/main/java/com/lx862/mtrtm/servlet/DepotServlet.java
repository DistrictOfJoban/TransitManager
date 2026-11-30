package com.lx862.mtrtm.servlet;

import org.mtr.core.serializer.JsonReader;
import org.mtr.core.simulation.Simulator;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectAVLTreeMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;

import java.util.function.Consumer;

public class DepotServlet extends CachingServlet {

    public DepotServlet(ObjectImmutableList<Simulator> simulators) {
        super(simulators);
    }

    @Override
    protected void onQuery(String endpoint, String content, Object2ObjectAVLTreeMap<String, String> parameters, JsonReader jsonReader, Simulator simulator, Consumer<JsonObject> sendResponse) {
        if(endpoint.isEmpty()) {
            new DepotListingServlet().onQuery(endpoint, content, parameters, jsonReader, simulator, sendResponse);
        } else {
            if(content.equals("schedule")) {
                new DepotScheduleServlet().onQuery(endpoint, content, parameters, jsonReader, simulator, sendResponse);
            } else {
                JsonObject errorObj = new JsonObject();
                errorObj.addProperty("error", "Not found.");
                sendResponse.accept(errorObj);
            }
        }
    }
}
