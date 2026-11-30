package com.lx862.mtrtm.servlet;

import com.lx862.mtrtm.mixin.InitAccessorMixin;
import com.lx862.mtrtm.mixin.MainAccessorMixin;
import com.lx862.mtrtm.mixin.SidingAccessorMixin;
import org.mtr.core.Main;
import org.mtr.core.data.*;
import org.mtr.core.serializer.JsonReader;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.com.google.gson.JsonArray;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectAVLTreeMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class DepotScheduleServlet implements TMServletResponder {

    @Override
    public void onQuery(String endpoint, String content, Object2ObjectAVLTreeMap<String, String> parameters, JsonReader jsonReader, Simulator simulator, Consumer<JsonObject> sendResponse) {
        String depotId = endpoint;

        Main tsc = InitAccessorMixin.mtrtm$getMain();
        for(Simulator data : ((MainAccessorMixin)tsc).mtrtm$getSimulators()) {
            Depot depot = new ArrayList<>(data.depots).stream().filter(e -> e.getHexId().equals(depotId)).findAny().orElse(null);
            if(depot != null) {
                JsonArray sidingArray = new JsonArray();

                for(Siding siding : depot.savedRails) {
                    boolean repeatInstruction = depot.getRepeatInfinitely();
                    LongArrayList sidingDepartures = ((SidingAccessorMixin)(Object)siding).mtrtm$getDepartures();

                    List<RoutePlatformSet> routePlatformCollection = new ArrayList<>();

                    for(int i = 0; i < depot.routes.size(); i++) {
                        Route route = depot.routes.get(i);
                        for(RoutePlatformData routePlatformData : route.getRoutePlatforms()) {
                            Route lastRoute = i == 0 ? null : Utilities.getElement(depot.routes, i - 1);
                            RoutePlatformData lastRoutePlatformData = lastRoute == null ? null : Utilities.getElement(lastRoute.getRoutePlatforms(), lastRoute.getRoutePlatforms().size()-1);

                            if (lastRoutePlatformData != null && routePlatformData.platform.getId() == lastRoutePlatformData.platform.getId()) {
                                if(!repeatInstruction) routePlatformCollection.remove(routePlatformCollection.size()-1);
                                routePlatformCollection.add(new RoutePlatformSet(route, routePlatformData));
                            } else {
                                routePlatformCollection.add(new RoutePlatformSet(route, routePlatformData));
                            }
                        }
                    }

                    ObjectArrayList<PathData> sidingPath = new ObjectArrayList<>();
                    sidingPath.addAll(((SidingAccessorMixin)(Object)siding).mtrtm$getPathSidingToMainRoute());
                    sidingPath.addAll(((SidingAccessorMixin)(Object)siding).mtrtm$getPathMainRoute());
                    sidingPath.addAll(((SidingAccessorMixin)(Object)siding).mtrtm$getPathMainRouteToSiding());

                    List<JourneyCheckpoint> checkpoints = new ArrayList<>();

                    if(!routePlatformCollection.isEmpty()) {
                        String runningRouteId = "0";
                        int routePlatformIndex = 0;

                        for(int i = 0; i < sidingPath.size(); i++) {
                            PathData path = sidingPath.get(i);

                            boolean isPlatform = path.getRail().isPlatform();
                            boolean isSiding = path.getRail().isSiding();

                            if (isSiding) {
                                if(i == sidingPath.size() - 1) {
                                    double arrivalTime = siding.getTimeAlongRoute(path.getEndDistance());
                                    double departureTime = -1;
                                    JourneyCheckpoint journeyCheckpoint = new JourneyCheckpoint(null, runningRouteId, siding.getName(), arrivalTime, departureTime, false, true);
                                    checkpoints.add(journeyCheckpoint);
                                }
                            } else if(isPlatform) {
                                RoutePlatformSet routePlatformSet = Utilities.getElement(routePlatformCollection, routePlatformIndex);
                                RoutePlatformData routePlatformData = routePlatformSet == null ? null : routePlatformSet.stopData();
                                if(routePlatformData != null) {
                                    if (routePlatformData.getPlatform().getId() == path.getSavedRailBaseId()) {
                                        runningRouteId = routePlatformSet.route().getHexId();

                                        Station area = routePlatformData.getPlatform().area;
                                        double arrivalTime = siding.getTimeAlongRoute(path.getEndDistance()-1);
                                        double departureTime = arrivalTime + path.getDwellTime();
                                        JourneyCheckpoint journeyCheckpoint = new JourneyCheckpoint(area, runningRouteId, routePlatformData.getPlatform().getName(), arrivalTime, departureTime, false, false);
                                        checkpoints.add(journeyCheckpoint);

                                        routePlatformIndex++;
                                    }
                                }
                            } else if(path.getDwellTime() == 1) { // TBS
                                double arrivalTime = siding.getTimeAlongRoute(path.getEndDistance());
                                double departureTime = arrivalTime + path.getDwellTime();
                                JourneyCheckpoint journeyCheckpoint = new JourneyCheckpoint(null, runningRouteId, "TBS", arrivalTime, departureTime, true, false);
                                checkpoints.add(journeyCheckpoint);
                            }
                        }
                    }

                    JsonObject jsonObject = new JsonObject();
                    jsonObject.addProperty("id", siding.getHexId());
                    jsonObject.addProperty("name", siding.getName());

                    JsonArray departureArray = new JsonArray();
                    JsonArray journeyTimeArray = new JsonArray();
                    for(Long departureTime : sidingDepartures) {
                        departureArray.add(departureTime);
                    }

                    for(JourneyCheckpoint checkpoint : checkpoints) {
                        journeyTimeArray.add(checkpoint.serialize());
                    }

                    jsonObject.add("departures", departureArray);
                    jsonObject.add("journeyTime", journeyTimeArray);

                    sidingArray.add(jsonObject);
                }

                JsonObject responseObject = new JsonObject();
                responseObject.add("sidings", sidingArray);
                sendResponse.accept(responseObject);
                return;
            }
        }

        JsonObject notFound = new JsonObject();
        notFound.addProperty("error", "Cannot find depot with id " + depotId + "!");
        sendResponse.accept(notFound);
    }

    public record JourneyCheckpoint(Station area, String runningRouteId, String trackName, double arrival, double departure, boolean isTbs, boolean isSiding) {
        public JsonObject serialize() {
            JsonObject entry = new JsonObject();
            entry.addProperty("areaId", area == null ? "0" : area.getHexId());
            entry.addProperty("routeId", runningRouteId);
            entry.addProperty("trackName", trackName);
            entry.addProperty("arrival", arrival);
            entry.addProperty("departure", departure);
            entry.addProperty("isTbs", isTbs);
            entry.addProperty("isSdg", isSiding);
            return entry;
        }
    }

    public record RoutePlatformSet(Route route, RoutePlatformData stopData) {}
}
