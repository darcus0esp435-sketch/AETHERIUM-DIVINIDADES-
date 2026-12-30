package com.aetherium.divinidades.core.card;

/** Botones de la ficha de una divinidad. */
public enum CardAction {
    CONTRACT("Contrato"), ACCEPT("Aceptar"), RENEW("Renovar"), REJECT("Rechazar"),
    CANCEL("Cancelar"), SEAL("Recibir sello"), STIGMA("Estigma"), CLOSE("Cerrar");

    private final String label;
    CardAction(String label) { this.label = label; }
    public String label() { return label; }
}
