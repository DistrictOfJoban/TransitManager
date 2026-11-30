package com.lx862.mtrtm.servlet;

import com.lx862.mtrtm.mixin.InitAccessorMixin;
import com.lx862.mtrtm.mixin.MainAccessorMixin;
import org.mtr.core.Main;
import org.mtr.core.data.*;
import org.mtr.core.serializer.JsonReader;
import org.mtr.core.simulation.Simulator;
import org.mtr.libraries.com.google.gson.JsonArray;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectAVLTreeMap;

import java.util.ArrayList;
import java.util.function.Consumer;

public class DepotListingServlet implements TMServletResponder {

    @Override
    public void onQuery(String endpoint, String content, Object2ObjectAVLTreeMap<String, String> parameters, JsonReader jsonReader, Simulator simulator, Consumer<JsonObject> sendResponse) {
        Main tsc = InitAccessorMixin.mtrtm$getMain();

        JsonObject responseObj = new JsonObject();
        JsonArray depotArray = new JsonArray();
        for(Simulator data : ((MainAccessorMixin)tsc).mtrtm$getSimulators()) {
            for(Depot depot : new ArrayList<>(data.depots)) {
                JsonObject depotObj = new JsonObject();
                depotObj.addProperty("id", depot.getHexId());
                depotObj.addProperty("name", depot.getName());
                depotObj.addProperty("color", depot.getColor());

                JsonArray depotRoutes = new JsonArray();
                for(Route route : depot.routes) {
                    JsonObject routeObj = new JsonObject();
                    routeObj.addProperty("id", route.getHexId());
                    routeObj.addProperty("name", route.getName());
                    routeObj.addProperty("routeNumber", route.getRouteNumber());
                    depotRoutes.add(routeObj);
                }
                depotObj.add("routes", depotRoutes);
                depotArray.add(depotObj);
            }
        }

        responseObj.add("depots", depotArray);

        for(var entry : parameters.entrySet()) {
            responseObj.addProperty("e_" + entry.getKey(), entry.getValue());
        }
        sendResponse.accept(responseObj);
    }
}
