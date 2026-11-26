
#define ENABLE_USER_AUTH
#define ENABLE_DATABASE

#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <FirebaseClient.h>

// ============================================
// DATOS DE CONEXION: COMPLETAR LOCALMENTE
// ============================================

#define WIFI_SSID "REEMPLAZAR_WIFI"
#define WIFI_PASSWORD "REEMPLAZAR_PASSWORD_WIFI"

#define API_KEY "REEMPLAZAR_API_KEY"

#define USER_EMAIL "esp321@casillero.com"
#define USER_PASSWORD "REEMPLAZAR_PASSWORD_ESP32"

#define DATABASE_URL "https://casillerointeligente-ea553-default-rtdb.firebaseio.com"

// ============================================
// PINES
// ============================================

const int SENSOR_PUERTA = 27;
const int SENSOR_LUZ = 34;
const int LED_ROJO = 25;
const int LED_VERDE = 26;

// ============================================
// FIREBASE
// ============================================

WiFiClientSecure ssl_client;

using AsyncClient = AsyncClientClass;
AsyncClient aClient(ssl_client);

UserAuth user_auth(API_KEY, USER_EMAIL, USER_PASSWORD, 3000);

FirebaseApp app;
RealtimeDatabase Database;

// ============================================
// VARIABLES
// ============================================

bool sensorPuertaActivo = true;
bool sensorLuzActivo = true;
bool modoAutomatico = true;

bool ledRojo = false;
bool ledVerde = false;

bool puertaAbierta = false;
bool estadoAnterior = false;
bool primerEstado = true;

int umbralLuz = 2000;
int nivelLuz = 0;

unsigned long ultimaLectura = 0;
const unsigned long INTERVALO = 5000;

// ============================================
// RESPUESTAS DE FIREBASE
// ============================================

void processData(AsyncResult &aResult) {

  if (!aResult.isResult()) return;

  if (aResult.isEvent()) {
    Serial.printf("Evento: %s\n",
                  aResult.eventLog().message().c_str());
  }

  if (aResult.isError()) {
    Serial.printf("Error Firebase: %s\n",
                  aResult.error().message().c_str());
  }

  if (aResult.available()) {

    String valor = aResult.c_str();
    valor.trim();

    String tarea = aResult.uid();

    Serial.print("Respuesta Firebase ");
    Serial.print(tarea);
    Serial.print(": ");
    Serial.println(valor);

    if (tarea == "getPuerta") {
      sensorPuertaActivo = (valor == "true");
    }

    else if (tarea == "getLuz") {
      sensorLuzActivo = (valor == "true");
    }

    else if (tarea == "getAutomatico") {
      modoAutomatico = (valor == "true");
    }

    else if (tarea == "getLedRojo") {
      ledRojo = (valor == "true");
    }

    else if (tarea == "getLedVerde") {
      ledVerde = (valor == "true");
    }

    else if (tarea == "getUmbral") {
      int nuevoUmbral = valor.toInt();

      if (nuevoUmbral >= 0 && nuevoUmbral <= 4095) {
        umbralLuz = nuevoUmbral;
      }
    }
  }
}

// ============================================
// CONEXION WIFI
// ============================================

void conectarWiFi() {

  Serial.print("Conectando al Wi-Fi...");

  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);

  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
  }

  Serial.println();
  Serial.println("Wi-Fi conectado.");
  Serial.print("IP: ");
  Serial.println(WiFi.localIP());
}

// ============================================
// LEER CONFIGURACION DE FIREBASE
// ============================================

void leerConfiguracion() {

  Database.get(aClient,
    "/casillero/configuracion/sensorPuertaActivo",
    processData, false, "getPuerta");

  Database.get(aClient,
    "/casillero/configuracion/sensorLuzActivo",
    processData, false, "getLuz");

  Database.get(aClient,
    "/casillero/configuracion/modoAutomatico",
    processData, false, "getAutomatico");

  Database.get(aClient,
    "/casillero/configuracion/ledRojo",
    processData, false, "getLedRojo");

  Database.get(aClient,
    "/casillero/configuracion/ledVerde",
    processData, false, "getLedVerde");

  Database.get(aClient,
    "/casillero/configuracion/umbralLuz",
    processData, false, "getUmbral");
}

// ============================================
// ACTUALIZAR SENSORES Y LEDS
// ============================================

void actualizarCasillero() {

  if (sensorPuertaActivo) {

    int lecturaPuerta = digitalRead(SENSOR_PUERTA);

    // Polaridad provisional: verificar con el iman.
    puertaAbierta = (lecturaPuerta == LOW);

    if (modoAutomatico) {
      digitalWrite(LED_ROJO, puertaAbierta ? HIGH : LOW);
      digitalWrite(LED_VERDE, puertaAbierta ? LOW : HIGH);
    }

    if (primerEstado || puertaAbierta != estadoAnterior) {

      estadoAnterior = puertaAbierta;
      primerEstado = false;

      Database.set<int>(
        aClient,
        "/casillero/estadoCasillero",
        puertaAbierta ? 1 : 0,
        processData,
        "setEstado"
      );
    }
  }

  if (!modoAutomatico) {
    digitalWrite(LED_ROJO, ledRojo ? HIGH : LOW);
    digitalWrite(LED_VERDE, ledVerde ? HIGH : LOW);
  }

  if (sensorLuzActivo) {

    nivelLuz = analogRead(SENSOR_LUZ);

    Database.set<int>(
      aClient,
      "/casillero/lecturaLuz",
      nivelLuz,
      processData,
      "setLecturaLuz"
    );

    Serial.print("Iluminacion: ");
    Serial.println(nivelLuz);

    if (nivelLuz < umbralLuz) {
      Serial.println("Iluminacion baja");
    } else {
      Serial.println("Iluminacion suficiente");
    }
  }
}

// ============================================
// SETUP
// ============================================

void setup() {

  Serial.begin(115200);

  pinMode(SENSOR_PUERTA, INPUT_PULLUP);

  pinMode(LED_ROJO, OUTPUT);
  pinMode(LED_VERDE, OUTPUT);

  analogReadResolution(12);

  digitalWrite(LED_ROJO, LOW);
  digitalWrite(LED_VERDE, LOW);

  conectarWiFi();

  ssl_client.setInsecure();

  initializeApp(
    aClient,
    app,
    getAuth(user_auth),
    processData,
    "authTask"
  );

  app.getApp<RealtimeDatabase>(Database);

  Database.url(DATABASE_URL);

  Serial.println("Sistema IoT iniciado.");
}

// ============================================
// LOOP
// ============================================

void loop() {

  app.loop();

  if (WiFi.status() != WL_CONNECTED) {
    conectarWiFi();
  }

  if (app.ready()) {

    if (millis() - ultimaLectura >= INTERVALO) {

      ultimaLectura = millis();

      leerConfiguracion();
      actualizarCasillero();
    }
  }
}
