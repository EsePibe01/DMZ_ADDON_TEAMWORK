package com.esepibe.dmzteamwork.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientCarryState {

    private static final Map<Integer, Integer> CARRIER_TO_CARRIED = new ConcurrentHashMap<>();
    private static final Map<Integer, Integer> CARRIED_TO_CARRIER = new ConcurrentHashMap<>();

    private ClientCarryState() {}

    public static void updateCarry(int carrierId, int carriedId, boolean active) {
        if (!active) {
            if (carrierId >= 0) {
                Integer oldCarried = CARRIER_TO_CARRIED.remove(carrierId);
                if (oldCarried != null) {
                    CARRIED_TO_CARRIER.remove(oldCarried);
                }
            }
            if (carriedId >= 0) {
                Integer oldCarrier = CARRIED_TO_CARRIER.remove(carriedId);
                if (oldCarrier != null) {
                    CARRIER_TO_CARRIED.remove(oldCarrier);
                }
            }
            return;
        }
        if (carrierId >= 0 && carriedId >= 0) {
            CARRIER_TO_CARRIED.put(carrierId, carriedId);
            CARRIED_TO_CARRIER.put(carriedId, carrierId);
        }
    }

    public static boolean isCarrying(int entityId) {
        return CARRIER_TO_CARRIED.containsKey(entityId);
    }

    public static boolean isBeingCarried(int entityId) {
        return CARRIED_TO_CARRIER.containsKey(entityId);
    }

    public static int getCarrierFor(int carriedId) {
        return CARRIED_TO_CARRIER.getOrDefault(carriedId, -1);
    }

    public static boolean isCarryPair(int idA, int idB) {
        if (idA < 0 || idB < 0) return false;
        Integer carriedByA = CARRIER_TO_CARRIED.get(idA);
        if (carriedByA != null && carriedByA == idB) return true;
        Integer carriedByB = CARRIER_TO_CARRIED.get(idB);
        return carriedByB != null && carriedByB == idA;
    }

    public static void clear() {
        CARRIER_TO_CARRIED.clear();
        CARRIED_TO_CARRIER.clear();
    }
}
