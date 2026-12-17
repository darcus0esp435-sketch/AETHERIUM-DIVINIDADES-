# Divinidades 0.2.0 — memoria relacional

- Relaciones y recuerdos se guardan en `divinity-relationships.yml`.
- Se recuperan al iniciar el plugin y se guardan tras cada nuevo evento.
- Sentimientos modelados: confianza, cariño, respeto, rivalidad, rencor y miedo.
- Valores limitados entre -100 y 100; hasta 500 recuerdos por relación.
- Comando administrativo de consulta: `/aediv relation <entidad> <uuid>`.
- La memoria no concede acceso al chat universal de divinidades ni a chats privados: las reglas de invitación y aceptación siguen intactas.
- La protección de Aevian contra la muerte definitiva no se modifica.
- Prueba de inmutabilidad de detalles de recuerdos.

**Alcance:** queda disponible la API para que los sistemas de conversación y eventos narrativos registren memorias; la generación automática de emociones por IA se desarrollará por separado.