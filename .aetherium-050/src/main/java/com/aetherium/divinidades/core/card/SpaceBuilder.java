package com.aetherium.divinidades.core.card;

/** Desplazamientos horizontales dentro de un título mediante caracteres de espacio con avance negativo o positivo (fuente del pack). */
public final class SpaceBuilder {
    private SpaceBuilder() {}

    /** Caracteres que, sumados, avanzan px píxeles (negativo = retroceder). Cada potencia de 2 de 1 a 128 tiene su carácter. */
    public static String move(int px) {
        StringBuilder sb = new StringBuilder();
        int remaining = Math.abs(px);
        int base = px < 0 ? 0xF800 : 0xF900;
        for (int bit = 128; bit >= 1; bit >>= 1) {
            while (remaining >= bit) { sb.append((char) (base + bit)); remaining -= bit; }
        }
        return sb.toString();
    }

    /** Avance total de una cadena construida con move. */
    public static int advance(String spaces) {
        int total = 0;
        for (char c : spaces.toCharArray()) {
            if (c >= 0xF901 && c <= 0xF980) total += c - 0xF900;
            else if (c >= 0xF801 && c <= 0xF880) total -= c - 0xF800;
            else throw new IllegalArgumentException("No es un carácter de espacio: " + (int) c);
        }
        return total;
    }
}
