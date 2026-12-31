# AETHERIUM-DIVINIDADES 0.3.7

Integra el parche funcional 0.6.0 de favores autónomos sobre la rama 0.3.6, conservando la plataforma Paper 26.4.1 y Java 25.

## Favores solicitados por las divinidades
- Una divinidad puede proponer un favor por iniciativa propia cuando su interés y favorabilidad hacia el jugador alcanzan el umbral.
- La propuesta se muestra como aviso con opciones de aceptar o rechazar.
- El tipo de favor se selecciona según el dominio y los rasgos de la divinidad.
- Solo puede existir un favor abierto por pareja divinidad-jugador y se aplica una espera de tres días entre propuestas.
- Un aviso no respondido caduca sin penalización. Rechazar tampoco tiene consecuencias.
- Un favor aceptado solo se completa al detectar un acontecimiento real registrado por el servidor.
- Los favores aceptados y no completados dentro del plazo fallan y aplican la consecuencia de favorabilidad ya definida.

## Configuración
```yaml
favors:
  autonomous: true
  deadline-days: 7
```

Los favores autónomos se pueden desactivar con `favors.autonomous: false`.
