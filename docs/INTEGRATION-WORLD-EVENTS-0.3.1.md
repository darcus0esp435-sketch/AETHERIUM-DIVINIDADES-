# Divinidades 0.3.1 — eventos tipados del mundo

Se agrega `DivinityWorldEventBridge` para normalizar acontecimientos originados por Economía, Portales, Grietas y Civilizaciones.

Tipos incluidos: compra/venta, viaje por portal, contribución a Grieta, tratado diplomático y ayuda a civilización.

- Cada evento se asocia a una entidad divina y al UUID del jugador.
- Los detalles se guardan como memoria mediante el bridge existente.
- Recordar una acción no modifica automáticamente cariño, respeto, confianza ni rencor.
- No cambia las reglas del chat universal ni la protección de Aevian contra la muerte definitiva.

Los módulos externos deben invocar el bridge después de confirmar la operación real; nunca registrar como ocurrido un viaje, pago o tratado rechazado.
