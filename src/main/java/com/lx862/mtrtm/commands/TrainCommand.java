package com.lx862.mtrtm.commands;

import com.lx862.mtrtm.data.TargetVehicle;
import com.lx862.mtrtm.mixin.*;
import com.lx862.mtrtm.util.DepartureIndexHelper;
import com.lx862.mtrtm.util.MtrUtil;
import com.lx862.mtrtm.util.Util;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.*;
import net.minecraft.world.phys.Vec3;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.core.Main;
import org.mtr.core.data.*;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.tool.Vector;
import org.mtr.mod.data.IGui;

public class TrainCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralCommandNode<CommandSourceStack> trainNode = dispatcher.register(Commands.literal("train")
                .requires(ctx -> ctx.hasPermission(2))
                .then(Commands.literal("clear")
                        .executes(TrainCommand::clearNearestTrain)
                )
                .then(Commands.literal("deploy")
                        .then(Commands.argument("departureIndex", StringArgumentType.greedyString())
                            .suggests(DepartureIndexHelper::suggestDepartureIndex)
                            .executes(TrainCommand::deploy)
                        )
                )
                .then(Commands.literal("dwell")
                        .then(Commands.literal("reset")
                                .executes(TrainCommand::resetDwell)
                        )
                        .then(Commands.literal("skip")
                            .executes(TrainCommand::skipDwell)
                        )
                        .then(Commands.literal("set")
                                .then(Commands.argument("milliseconds", LongArgumentType.longArg(0))
                                    .executes(TrainCommand::setElapsedDwell)
                                )
                        )
                )
                .then(Commands.literal("jump")
                        .then(Commands.literal("siding")
                                .executes(context -> jump(context, true, false, false, false, true, -1))
                        )
                        .then(Commands.literal("next")
                                .then(Commands.literal("platform")
                                        .executes(context -> jump(context, true, false, true, false, false, -1))
                                )
                                .then(Commands.literal("path")
                                        .executes(context -> jump(context, true, true, false, false, false, -1))
                                )
                                .then(Commands.literal("stop")
                                        .executes(context -> jump(context, true, false, false, true, false, -1))
                                )
                        )
                        .then(Commands.literal("previous")
                                .then(Commands.literal("platform")
                                        .executes(context -> jump(context, false, false, true, false, false, -1))
                                )
                                .then(Commands.literal("path")
                                        .executes(context -> jump(context, false, true, false, false, false, -1))
                                )
                        )
                        .then(Commands.literal("distance")
                                .then(Commands.argument("distanceShift", IntegerArgumentType.integer())
                                        .executes(context -> jump(context, false, false, false, false, false, IntegerArgumentType.getInteger(context, "distanceShift")))
                                )
                        )
                )
                .then(Commands.literal("skipManualDrivingTimeout")
                        .executes(TrainCommand::skipManualDrivingTimeout)
                )
                .executes(TrainCommand::printVehicleInfo)
        );

        dispatcher.register(
                Commands.literal("train_at")
                        .requires(ctx -> ctx.hasPermission(2))
                        .then(Commands.argument("pos", Vec3Argument.vec3())
                                .redirect(trainNode, ctx -> ctx.getSource().withPosition(Vec3Argument.getVec3(ctx, "pos")))
                                .executes(ctx -> {
                                    return TrainCommand.printVehicleInfo(ctx.copyFor(ctx.getSource().withPosition(Vec3Argument.getVec3(ctx, "pos"))));
                                })
                        )
        );
    }

    private static int deploy(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        String chosenDepartureIndex = StringArgumentType.getString(context, "departureIndex");
        int departureIndex = Integer.MAX_VALUE;
        try {
            departureIndex = Integer.parseInt(chosenDepartureIndex);
        } catch (NumberFormatException e) {
            try {
                departureIndex = Integer.parseInt(chosenDepartureIndex.substring(2).split(" ")[0]);
            } catch (Exception ignored) {
            }
        }

        Main tsc = InitAccessorMixin.mtrtm$getMain();
        Simulator simulator = MtrUtil.getSimulator(((MainAccessorMixin)tsc).mtrtm$getSimulators(), context.getSource().getLevel());
        TargetVehicle targetVehicle = requireNearestVehicle(context);
        long sidingId = targetVehicle.vehicle.vehicleExtraData.getSidingId();
        Siding siding = simulator.sidingIdMap.get(sidingId);
        if(siding == null) return 0;
        LongArrayList sidingDepartures = ((SidingAccessorMixin)(Object)siding).mtrtm$getDepartures();


        if(departureIndex != -1) {
            LongArrayList usedDepartureIndex = new LongArrayList();
            ((SidingAccessorMixin)(Object)siding).mtrtm$getVehicles().forEach(e -> {
                usedDepartureIndex.add(e.getDepartureIndex());
            });

            if(usedDepartureIndex.contains(departureIndex)) {
                context.getSource().sendFailure(Component.literal("Train already deployed!"));
                return 0;
            }
        }

        if(departureIndex == Integer.MAX_VALUE || departureIndex >= sidingDepartures.size()) {
            context.getSource().sendFailure(Component.literal("Invalid departure index."));
            return 0;
        }

        targetVehicle.vehicle.startUp(departureIndex, departureIndex == -1 ? (((NameColorDataBaseSchemaAccessorMixin)targetVehicle.vehicle).mtrtm$getData().getCurrentMillis()) : sidingDepartures.getLong(departureIndex));

        final int departureIndexToUse = departureIndex;
        context.getSource().sendSuccess(() -> Component.literal("Deploying vehicle with departure index " + departureIndexToUse + " (Siding " + siding.getName() + ")...").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int jump(CommandContext<CommandSourceStack> context, boolean next, boolean isPath, boolean isPlatform, boolean isNextStop, boolean isSiding, double distance) throws CommandSyntaxException {
        TargetVehicle targetVehicle = requireNearestVehicle(context);

        VehicleSchemaAccessorMixin vehicleAccessor = ((VehicleSchemaAccessorMixin)targetVehicle.vehicle);
        double currentRailProgress = vehicleAccessor.mtrtm$getRailProgress();
        double newRailProgress = -1;
        int pathIndex = -1;
        if(isNextStop) {
            newRailProgress = targetVehicle.vehicle.vehicleExtraData.immutablePath.get((int)vehicleAccessor.mtrtm$getNextStoppingIndexAto()).getEndDistance();
        } else if(isSiding) {
            newRailProgress = targetVehicle.vehicle.vehicleExtraData.immutablePath.get(0).getEndDistance();
        } else if(isPlatform) {
            var vehiclePath = new ObjectImmutableList<>(targetVehicle.vehicle.vehicleExtraData.immutablePath);
            boolean justOneMorePath = false;
            for(int i = 0; i < vehiclePath.size(); i++) {
                int pIndex;
                if(next) {
                    pIndex = i;
                } else {
                    pIndex = vehiclePath.size() - 1 - i;
                }

                PathData path = vehiclePath.get(pIndex);

                boolean isStoppablePlatform = path.getDwellTime() > 0;

                if((isPlatform && isStoppablePlatform) || isPath) {
                    double dist = path.getEndDistance();
                    if(next && dist > currentRailProgress) {
                        newRailProgress = dist;
                        pathIndex = pIndex;
                        break;
                    }

                    if(!next && dist < currentRailProgress) {
                        if((targetVehicle.speedKmh == 0) || isPlatform || (targetVehicle.speedKmh > 0 && justOneMorePath) /* 1 more path if train is running */) {
                            newRailProgress = dist;
                            pathIndex = pIndex;
                            break;
                        }

                        justOneMorePath = true;
                    }
                }
            }
        } else {
            newRailProgress = currentRailProgress + distance;
        }

        if(newRailProgress != -1) {
            final double finalTargetDistance = Math.round(newRailProgress);
            vehicleAccessor.mtrtm$setNextStoppingIndexAto(Math.max(pathIndex, vehicleAccessor.mtrtm$getNextStoppingIndexAto()));
            vehicleAccessor.mtrtm$setRailProgress(newRailProgress);
            ((VehicleExtraDataAccessorMixin)targetVehicle.vehicle.vehicleExtraData).mtrtm$forceUpdate(true);
            context.getSource().sendSuccess(() -> Component.literal("Jumped to distance " + finalTargetDistance + "m.").withStyle(ChatFormatting.GREEN), false);
        } else {
            context.getSource().sendFailure(Component.literal("Cannot find the next path to stop to."));
            return 0;
        }
        return 1;
    }

    private static int clearNearestTrain(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Main tsc = InitAccessorMixin.mtrtm$getMain();
        Simulator simulator = MtrUtil.getSimulator(((MainAccessorMixin)tsc).mtrtm$getSimulators(), context.getSource().getLevel());
        TargetVehicle targetVehicle = requireNearestVehicle(context);

        long sidingId = targetVehicle.vehicle.vehicleExtraData.getSidingId();
        Siding trainSiding = simulator.sidingIdMap.get(sidingId);

        ((SidingAccessorMixin)(Object)trainSiding).mtrtm$getVehicles().removeIf(vehicle -> vehicle.getId() == targetVehicle.vehicle.getId());
        context.getSource().sendSuccess(() -> Component.literal("Train cleared!").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int skipDwell(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TargetVehicle targetVehicle = requireNearestVehicle(context);

        ((VehicleSchemaAccessorMixin)targetVehicle.vehicle).mtrtm$setElapsedDwellTime(targetVehicle.totalDwellTime);
        context.getSource().sendSuccess(() -> Component.literal("Dwell time skipped!").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int resetDwell(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TargetVehicle targetVehicle = requireNearestVehicle(context);

        ((VehicleSchemaAccessorMixin)targetVehicle.vehicle).mtrtm$setElapsedDwellTime(0);
        context.getSource().sendSuccess(() -> Component.literal("Dwell time reset! " + Util.getReadableTimeMs(targetVehicle.totalDwellTime) + " left.").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int skipManualDrivingTimeout(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TargetVehicle targetVehicle = requireNearestVehicle(context);

        ((VehicleAccessorMixin)targetVehicle.vehicle).mtrtm$setManualCooldown(0);
        context.getSource().sendSuccess(() -> Component.literal("Skipped manual driving timeout!").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int setElapsedDwell(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TargetVehicle targetVehicle = requireNearestVehicle(context);
        long dwellTime = LongArgumentType.getLong(context, "milliseconds");

        ((VehicleSchemaAccessorMixin)targetVehicle.vehicle).mtrtm$setElapsedDwellTime(dwellTime);
        context.getSource().sendSuccess(() -> Component.literal("Dwell time set to " + dwellTime + "ms! " + Util.getReadableTimeMs(targetVehicle.totalDwellTime - dwellTime) + " left.").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    public static TargetVehicle requireNearestVehicle(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayer();
        Main tsc = InitAccessorMixin.mtrtm$getMain();
        Simulator simulator = MtrUtil.getSimulator(((MainAccessorMixin)tsc).mtrtm$getSimulators(), context.getSource().getLevel());
        Vec3 pos = context.getSource().getPosition();
        Vector targetPosition = Util.toVector(pos);

        TargetVehicle targetVehicle = MtrUtil.getNearestTrain(player, targetPosition, simulator);

        if(targetVehicle == null) {
            throw new SimpleCommandExceptionType(Component.literal("Cannot find the nearest vehicle!")).create();
        }
        return targetVehicle;
    }

    public static int printVehicleInfo(CommandContext<CommandSourceStack> context) {
        try {
            Main tsc = InitAccessorMixin.mtrtm$getMain();
            Simulator simulator = MtrUtil.getSimulator(((MainAccessorMixin)tsc).mtrtm$getSimulators(), context.getSource().getLevel());
            Vector targetPosition = Util.toVector(context.getSource().getPosition());
            TargetVehicle targetVehicle = requireNearestVehicle(context);
            double currentRailProgress = ((VehicleSchemaAccessorMixin)targetVehicle.vehicle).mtrtm$getRailProgress();

            Siding siding = simulator.sidings.stream().filter(sdg -> sdg.getId() == targetVehicle.vehicle.vehicleExtraData.getSidingId()).findFirst().orElse(null);
            if(siding == null) {
                context.getSource().sendSuccess(() -> Component.literal("Cannot find corresponding siding.").withStyle(ChatFormatting.RED), false);
                return 1;
            }

            Depot depot = siding.area;
            if(depot == null) {
                context.getSource().sendSuccess(() -> Component.literal("No depot associated with this siding.").withStyle(ChatFormatting.RED), false);
                return 1;
            }

            String currentRouteName = MtrUtil.getRouteName(targetVehicle.vehicle.vehicleExtraData.getThisRouteName());
            if(currentRouteName.isEmpty()) currentRouteName = "N/A";
            final int currentRouteColor = targetVehicle.vehicle.vehicleExtraData.getThisRouteColor();
            String currentRouteDestination = null;
            String dwellString;

            double remainingDwell = (targetVehicle.totalDwellTime - targetVehicle.elapsedDwellTime);
            int displayedDwell = (int)Math.round(remainingDwell);
            if(remainingDwell < 0) {
                dwellString = "0s (" + Util.getReadableTimeMs(displayedDwell) + " overdue)";
            } else {
                dwellString = Util.getReadableTimeMs(displayedDwell);
            }

            Route runningRoute = simulator.routeIdMap.get(targetVehicle.vehicle.vehicleExtraData.getThisRouteId());
            Platform lastRoutePlatform = null;
            if(runningRoute != null && !runningRoute.getRoutePlatforms().isEmpty()) {
                lastRoutePlatform = runningRoute.getRoutePlatforms().get(runningRoute.getRoutePlatforms().size()-1).getPlatform();
                Station lastStation = lastRoutePlatform.area;
                if(lastStation == null) {
                    Position midPos = lastRoutePlatform.getMidPosition();
                    currentRouteDestination = "Platform " + lastRoutePlatform.getName() + " (" + midPos.getX() + ", " + midPos.getY() + ", " + midPos.getZ()  + ")";
                } else {
                    currentRouteDestination = IGui.formatStationName(lastStation.getName()) + " (" + lastRoutePlatform.getName() + ")";
                }
            }

            final String depotSidingName = IGui.formatStationName(depot.getName())  + " (Siding " + siding.getName() + ")";

            MutableComponent consistConfigurationText = Component.literal("");
            for(VehicleCar car : targetVehicle.vehicle.vehicleExtraData.immutableVehicleCars) {
                consistConfigurationText.append(car.getVehicleId() + " (" + car.getLength() + "m)\n");
            }

            MutableComponent manualTimeRemainingText = Component.literal(Util.getReadableTimeMs(targetVehicle.manualCooldownMs)).withStyle(ChatFormatting.GREEN);
            MutableComponent distanceToStopText = Component.literal(Math.round(targetVehicle.vehicle.vehicleExtraData.getStoppingPoint() - currentRailProgress) + "m").withStyle(ChatFormatting.GREEN);
            MutableComponent depotNameText = Component.literal(depotSidingName).setStyle(Style.EMPTY.withColor(depot.getColor()));
            MutableComponent routeNameText = Component.literal(currentRouteName).setStyle(Style.EMPTY.withColor(currentRouteColor));
            MutableComponent destinationText = currentRouteDestination == null ? null : Component.literal(currentRouteDestination).withStyle(ChatFormatting.GREEN);
            MutableComponent dwellText = Component.literal(dwellString).withStyle(ChatFormatting.GREEN);
            MutableComponent runningModeText = Component.literal(targetVehicle.isManual ? targetVehicle.isCurrentlyManual ? "Manual" : "ATO (Manual Available)" : "ATO").withStyle(ChatFormatting.GREEN);
            String title = targetVehicle.vehicle.getHexId() + " (" + targetVehicle.positions.length + "-cars)";

            int doorBlockerCount = 0;

            StringBuilder ridingEntitiesStr = new StringBuilder();
            StringBuilder ridingEntitiesDoorBlockerStr = new StringBuilder();
            for(int i = 0; i < targetVehicle.ridingEntities.size(); i++) {
                VehicleRidingEntity vehicleRidingEntity = targetVehicle.ridingEntities.get(i);
                ServerPlayer ridingPlayer = context.getSource().getServer().getPlayerList().getPlayer(vehicleRidingEntity.uuid);
                if(ridingPlayer != null) {
                    ridingEntitiesStr.append(String.format("%s (Car %d)", ridingPlayer.getGameProfile().getName(), vehicleRidingEntity.getRidingCar()+1));
                    if(i != targetVehicle.ridingEntities.size()-1) {
                        ridingEntitiesStr.append("\n");
                    }

                    if(vehicleRidingEntity.getDoorOverride()) {
                        ridingEntitiesDoorBlockerStr.append(String.format("%s (Car %d)", ridingPlayer.getGameProfile().getName(), vehicleRidingEntity.getRidingCar()+1)).append("\n");
                        doorBlockerCount++;
                    }
                }
            }

            context.getSource().sendSuccess(() -> Component.literal("===== " + title + " =====").withStyle(ChatFormatting.GREEN), false);
            context.getSource().sendSuccess(() -> Component.literal("Consists: (Hover Here)").setStyle(Style.EMPTY.withColor(ChatFormatting.GOLD).withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, consistConfigurationText.withStyle(ChatFormatting.GREEN)))), false);
            Util.sendKeyValueFeedback(context, Component.literal("Depot/Siding: "), teleportToSavedRailText(depotNameText, siding));
            Util.sendKeyValueFeedback(context, Component.literal("Departure: "), Component.literal(String.valueOf(targetVehicle.vehicle.getDepartureIndex())).withStyle(ChatFormatting.GREEN));
            Util.sendKeyValueFeedback(context, Component.literal("Rail Progress: "), Component.literal(String.format("%.1f", currentRailProgress) + "m").withStyle(ChatFormatting.GREEN));
            Util.sendKeyValueFeedback(context, Component.literal("Distance to stop: "), distanceToStopText);
            Util.sendKeyValueFeedback(context, Component.literal("Relative distance: "), Component.literal(Math.round(Util.getManhattenDistance(targetVehicle.positions[targetVehicle.closestCar], targetPosition)) + "m").withStyle(ChatFormatting.GREEN));
            Util.sendKeyValueFeedback(context, Component.literal("Mode: "), runningModeText);
            if(targetVehicle.isManual && targetVehicle.isCurrentlyManual) {
                Util.sendKeyValueFeedback(context, Component.literal("Switching to ATO in: "), manualTimeRemainingText);
            }
            Util.sendKeyValueFeedback(context, Component.literal("Running Route: "), routeNameText);
            Util.sendKeyValueFeedback(context, Component.literal("Schedule Deviation: "), getDeviationText(targetVehicle.vehicle));
            if(targetVehicle.speedKmh == 0 && targetVehicle.totalDwellTime > 0) {
                Util.sendKeyValueFeedback(context, Component.literal("Dwell left: "), dwellText);
            }

            if(destinationText != null) {
                Util.sendKeyValueFeedback(context, Component.literal("Destination: "), teleportToSavedRailText(destinationText, lastRoutePlatform));
            }

            if(!targetVehicle.ridingEntities.isEmpty()) {
                HoverEvent hoverEvent = new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(ridingEntitiesStr.toString()).withStyle(ChatFormatting.GREEN));
                context.getSource().sendSuccess(() -> Component.literal(String.format("Riding players (%d): (Hover Here)", targetVehicle.ridingEntities.size())).setStyle(Style.EMPTY.withColor(ChatFormatting.GOLD).withHoverEvent(hoverEvent)), false);
            }

            if(!ridingEntitiesDoorBlockerStr.isEmpty()) {
                HoverEvent hoverEvent = new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(ridingEntitiesDoorBlockerStr.toString()).withStyle(ChatFormatting.GREEN));
                int finalDoorBlockerCount = doorBlockerCount;
                context.getSource().sendSuccess(() -> Component.literal(String.format("Door blockers (%d): (Hover Here)", finalDoorBlockerCount)).setStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW).withHoverEvent(hoverEvent)), false);
            }
            return 1;
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException(e);
        }
    }

    private static MutableComponent teleportToSavedRailText(MutableComponent originalText, SavedRailBase<?, ?> savedRail) {
        if(savedRail == null) return originalText;
        Position midPos = savedRail.getMidPosition();
        HoverEvent hoverEventTp = new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to teleport").withStyle(ChatFormatting.GREEN));
        ClickEvent clickEventTp = new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tp " + midPos.getX() + " " + midPos.getY() + " " + midPos.getZ());
        return originalText.withStyle(ChatFormatting.UNDERLINE).withStyle(e -> e.withHoverEvent(hoverEventTp).withClickEvent(clickEventTp));
    }

    private static MutableComponent getDeviationText(Vehicle vehicle) {
        long deviation = ((VehicleAccessorMixin)vehicle).mtrtm$getDeviation();
        if(deviation > 0) {
            return Component.literal("+" + Util.getReadableTimeMs(Math.abs(deviation))).withStyle(ChatFormatting.RED);
        } else if(deviation < 0) {
            return Component.literal("-" + Util.getReadableTimeMs(Math.abs(deviation))).withStyle(ChatFormatting.GREEN);
        } else {
            return Component.literal("On-Time").withStyle(ChatFormatting.GREEN);
        }
    }
}
