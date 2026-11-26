
/*
 * ==========================================
 *       CASILLERO INTELIGENTE - ESP32
 *       Prueba de sensores y actuadores
 * ==========================================
 *
 * Sensores:
 *   KY-021 -> GPIO 27 (puerta)
 *   KY-018 -> GPIO 34 (iluminacion)
 *
 * LEDs:
 *   Rojo  -> GPIO 25
 *   Verde -> GPIO 26
 *
 * Monitor Serie: 115200 baudios
 */

const int SENSOR_PUERTA = 27;
const int SENSOR_LUZ = 34;
const int LED_ROJO = 25;
const int LED_VERDE = 26;

// Configuracion
int umbralLuz = 2000;

bool sensorPuertaActivo = true;
bool sensorLuzActivo = true;
bool modoAutomatico = true;

bool ledRojo = false;
bool ledVerde = false;

unsigned long ultimaLectura = 0;


// ==========================================
// CONFIGURACION INICIAL
// ==========================================

void setup() {
  Serial.begin(115200);

  pinMode(SENSOR_PUERTA, INPUT_PULLUP);
  pinMode(LED_ROJO, OUTPUT);
  pinMode(LED_VERDE, OUTPUT);

  analogReadResolution(12);
  analogSetPinAttenuation(SENSOR_LUZ, ADC_11db);

  // Comprobacion inicial de LEDs
  digitalWrite(LED_ROJO, HIGH);
  digitalWrite(LED_VERDE, HIGH);
  delay(1000);

  digitalWrite(LED_ROJO, LOW);
  digitalWrite(LED_VERDE, LOW);

  Serial.println();
  Serial.println("==================================");
  Serial.println("       CASILLERO INTELIGENTE");
  Serial.println("==================================");
  Serial.println("Sistema iniciado correctamente.");
  Serial.println();
  Serial.println("COMANDOS DISPONIBLES:");
  Serial.println("P1 / P0 : Sensor de puerta ON/OFF");
  Serial.println("L1 / L0 : Sensor de luz ON/OFF");
  Serial.println("A1 / A0 : Modo automatico/manual");
  Serial.println("R1 / R0 : LED rojo ON/OFF (manual)");
  Serial.println("V1 / V0 : LED verde ON/OFF (manual)");
  Serial.println("U2000   : Cambiar umbral de luz");
  Serial.println("==================================");
}


// ==========================================
// PROCESAMIENTO DE COMANDOS
// ==========================================

void procesarComando(String comando) {
  comando.trim();

  if (comando == "P1") {
    sensorPuertaActivo = true;
    Serial.println("[OK] Sensor de puerta activado.");
  }
  else if (comando == "P0") {
    sensorPuertaActivo = false;
    Serial.println("[OK] Sensor de puerta desactivado.");
  }
  else if (comando == "L1") {
    sensorLuzActivo = true;
    Serial.println("[OK] Sensor de luz activado.");
  }
  else if (comando == "L0") {
    sensorLuzActivo = false;
    Serial.println("[OK] Sensor de luz desactivado.");
  }
  else if (comando == "A1") {
    modoAutomatico = true;
    Serial.println("[OK] Modo automatico activado.");
  }
  else if (comando == "A0") {
    modoAutomatico = false;
    Serial.println("[OK] Modo manual activado.");
  }
  else if (comando == "R1" && !modoAutomatico) {
    ledRojo = true;
    Serial.println("[OK] LED rojo encendido.");
  }
  else if (comando == "R0" && !modoAutomatico) {
    ledRojo = false;
    Serial.println("[OK] LED rojo apagado.");
  }
  else if (comando == "V1" && !modoAutomatico) {
    ledVerde = true;
    Serial.println("[OK] LED verde encendido.");
  }
  else if (comando == "V0" && !modoAutomatico) {
    ledVerde = false;
    Serial.println("[OK] LED verde apagado.");
  }
  else if (comando.startsWith("U")) {
    int nuevoUmbral = comando.substring(1).toInt();

    if (nuevoUmbral >= 0 && nuevoUmbral <= 4095) {
      umbralLuz = nuevoUmbral;
      Serial.print("[OK] Nuevo umbral: ");
      Serial.println(umbralLuz);
    } else {
      Serial.println("[ERROR] Umbral fuera de rango.");
    }
  }
  else {
    Serial.println("[ERROR] Comando no valido o no permitido.");
  }
}


// ==========================================
// LECTURA DEL SENSOR DE LUZ
// ==========================================

void leerSensorLuz() {
  if (!sensorLuzActivo) return;

  if (millis() - ultimaLectura >= 1000) {
    ultimaLectura = millis();

    int nivelLuz = analogRead(SENSOR_LUZ);
    int voltaje = analogReadMilliVolts(SENSOR_LUZ);

    Serial.println();
    Serial.println("----------- SENSOR DE LUZ -----------");

    Serial.print("Nivel analogico : ");
    Serial.println(nivelLuz);

    Serial.print("Voltaje         : ");
    Serial.print(voltaje);
    Serial.println(" mV");

    Serial.print("Estado          : ");
    Serial.println(
      nivelLuz < umbralLuz ? "Iluminacion baja" : "Iluminacion suficiente"
    );

    Serial.println("-------------------------------------");
  }
}


// ==========================================
// CONTROL DEL CASILLERO Y LOS LEDs
// ==========================================

void controlarCasillero() {
  if (modoAutomatico) {

    if (sensorPuertaActivo) {
      int lecturaPuerta = digitalRead(SENSOR_PUERTA);
      bool puertaAbierta = (lecturaPuerta == LOW);

      digitalWrite(LED_ROJO, puertaAbierta ? HIGH : LOW);
      digitalWrite(LED_VERDE, puertaAbierta ? LOW : HIGH);

      Serial.print("Estado del casillero: ");
      Serial.println(puertaAbierta ? "ABIERTO" : "CERRADO");
    }
    else {
      digitalWrite(LED_ROJO, LOW);
      digitalWrite(LED_VERDE, LOW);
    }

  } else {
    digitalWrite(LED_ROJO, ledRojo ? HIGH : LOW);
    digitalWrite(LED_VERDE, ledVerde ? HIGH : LOW);
  }
}


// ==========================================
// BUCLE PRINCIPAL
// ==========================================

void loop() {

  if (Serial.available()) {
    String comando = Serial.readStringUntil('\n');
    procesarComando(comando);
  }

  controlarCasillero();
  leerSensorLuz();

  delay(300);
}
