package com.aetherium.divinidades.integration;

import java.util.UUID;

/** Puerta opcional para que otro módulo (objetos personalizados, reliquias) entregue ítems. Si no existe, se usa la entrega de ítems de Minecraft. */
public interface ItemDeliveryGateway {
    enum Result { DELIVERED, INVENTORY_FULL, PLAYER_OFFLINE, REJECTED }

    Result deliver(UUID player, String itemKey, int amount, String transactionId);
}
