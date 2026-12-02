# JOX3 Remote

Control remoto para el TV box **Mecool KM2** (y cualquier Android TV) desde el celular.

- **Control:** cruceta con OK, atrás, inicio, menú, volumen, play/pausa, adelantar/atrasar y encendido.
  Dejar presionado repite la tecla, como el control físico. Los botones de volumen del celular manejan el volumen del TV.
- **Escribir:** lo que escribas en el celular aparece en el buscador del TV.
- **Apps:** lista de las apps del TV box con su ícono; tocas una y se abre en el TV. Dejándola presionada se puede cerrar.

## Cómo funciona

La app se conecta al TV box por ADB a través del Wi‑Fi (puerto 5555). La primera vez instala en el TV
un pequeño **ayudante** (`tvhelper/`, sin ícono) que le pasa al celular la lista de apps con sus íconos
y recibe las teclas con respuesta inmediata. Funciona en TV box de 32 bits.

## Preparar el TV box (una sola vez)

1. Configuración → Preferencias del dispositivo → Información → presionar 7 veces **Compilación**.
2. Configuración → Preferencias del dispositivo → **Opciones para desarrolladores** → activar **Depuración USB**.
3. Celular y TV box en la misma red Wi‑Fi.
4. Al conectar, aceptar en el TV **«Permitir siempre desde este equipo»**.

## Compilar

GitHub Actions compila en cada cambio (`.github/workflows/build.yml`). Para firmar siempre con la misma
llave (y poder actualizar sin desinstalar) se usan los secretos `SIGNING_KEYSTORE_BASE64` y
`SIGNING_STORE_PASSWORD`.

La conexión ADB usa una copia de [dadb](https://github.com/mobile-dev-inc/dadb) (Apache 2.0) en `app/src/main/java/dadb`.
