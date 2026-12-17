# VIGÍA 0.2-motion-alpha — Samsung Galaxy S9+ / Android 10

## Estado de entrega
La compilación Android se comprueba mediante GitHub Actions. **No hay validación física del detector automático ni de la cámara con pantalla apagada** hasta probarlo en el S9+.

## Funciones implementadas en código
- Grabación manual de videos MP4 H.264 con la pantalla abierta.
- Vigilancia automática iniciada desde la pantalla principal: servicio en primer plano con notificación y botón DETENER.
- Detectores de cambios locales de imagen (luminancia, ignora cambios globales), de movimiento físico por acelerómetro y de cambios importantes de luz.
- Grabación automática de 10, 30 o 60 segundos al detectar un evento, con reinicio del análisis al finalizar.
- Ajuste de sensibilidad; preferencias guardadas, aplicadas al volver a activar vigilancia.
- Estado visible de servicio y errores en la pantalla principal y en la notificación.
- Política de batería y almacenamiento para detener ante estado crítico.
- Galería interna para videos y fotos existentes, con eliminación confirmada.
- Alerta local al inicio de una grabación. Entrega al smartwatch depende de su app de vinculación.

## Limitaciones
- El servicio foreground utiliza un SurfaceTexture sin vista para analizar la cámara. Su funcionamiento y estabilidad con la pantalla bloqueada dependen del firmware; falta prueba real en S9+.
- La captura automática al bloquear la pantalla y la grabación H.264 iniciada desde el servicio **no están validadas en hardware**.
- Las fotos cada 5 segundos, audio, PIN y selección de cámara frontal no están implementados.
- No existe captura silenciosa garantizada: Android muestra notificación obligatoria y otros indicadores de privacidad aplicables.
- Los archivos son privados de la aplicación y pueden no aparecer en Mis archivos. No son recuperables tras desinstalación sin copia.
- Sin envío a internet ni acceso remoto.
- Esta versión es experimental y no debe considerarse un sistema de seguridad fiable sin pruebas físicas.

## Instalación paralela temporal
La beta usa el ID de aplicación `com.vigia.app.motiontrial`, diferente de la versión manual `com.vigia.app`. Se instala al lado de la versión anterior para no borrarla ni perder sus videos. Los archivos de una no aparecen automáticamente en la otra. Las APK debug de CI pueden usar claves de firma diferentes entre ejecuciones; no actualices esta beta mediante otra compilación sin validar la firma.

## Prueba de instalación
1. Obtener artefacto VIGIA-debug desde el último GitHub Actions verde en rama vigia-android. Abrir ZIP e instalar APK debug.
2. En S9+, abrir VIGÍA y conceder permiso de cámara.
3. Guardar resolución 480p, duración 10 s y sensibilidad alta para el primer ensayo. Activar detección automática.
4. Mover la mano delante de la cámara trasera durante varios segundos. Comprobar que la notificación cambia a «Grabando por Movimiento en la imagen». Luego revisar «VER GRABACIONES».
5. Repetir moviendo físicamente el teléfono. Probar con pantalla bloqueada. Si aparece fallo de grabación o cámara, anotar literalmente el mensaje visible.
6. Detener vigilancia desde la app o la notificación.
