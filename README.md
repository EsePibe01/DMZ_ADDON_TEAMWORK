# DMZ Teamwork (`dmz_teamwork`) — v1.6.0

Addon cooperativo para **DragonMineZ** (Minecraft Forge `1.20.1`) diseñado para potenciar el juego en equipo durante combates contra jefes, World Bosses, Sagas y la búsqueda de las Esferas del Dragón, integrándose directamente con los eventos nativos de DragonMineZ (`DMZEvent`, `PartyManager`, `WorldBossManager` y `WorldBossContribution`).

---

## Características Principales

### 1. Rescate y Soporte en Combate
* **Lanzamiento y pase aéreo de Semillas del Ermitaño, Pothara e Insectos (`I` / `B`):**
  * Mantén **`I`** para cargar y lanzar hasta **`45` bloques** (configurable entre `15` y `80`), con física adaptada a pases largos y estelas visuales diferenciadas por ítem (verde jade para Semillas, dorado/divino para Pothara y lima/ámbar para Insectos).
  * Usa la **rueda del ratón** mientras cargas para alternar entre aliados, *Lanzamiento libre* o la ranura roja **`[Cancelar lanzamiento]`** sin gastar cooldown.
  * Tu compañero puede interceptarlo en el aire con **`B`** (con soporte para auto-equipar Pothara en Curios).
* **Reanimación de aliados en KO (`K`):**
  * Mantén **`K`** cerca de un compañero caído para entregarle una Semilla del Ermitaño (`1.5` s de canalización validada en servidor), con **`0.3` s de gracia contra empuje (*knockback*)** para evitar cortes injustos en jefes.
* **Rescate en Esfera de Ki (`Shift + Clic Derecho` o tecla opcional):**
  * Levanta a un aliado en KO dentro de una esfera de energía con el color de tu raza para sacarlo del peligro y soltarlo sano y salvo en tierra. Incluye tecla dedicada opcional (sin asignar por defecto).
* **Impulso de Ki de Rescate (tecla sin asignar):**
  * *Burst* de velocidad hacia un compañero en KO dentro de tu cono de visión (`6`–`28` bloques), con estela del color de tu raza y frenado suave automático a `2.6` bloques para no pasarte de largo.
* **Curación canalizada con Ki estilo Dende (tecla personalizable):**
  * Curación balanceada (`9.5%` PS base, tope de `21%` por pulso, costo de `30%` de Ki) con bonos por raza (Namek `+15%`, Glind `+12%`, Majin `+10%`) y clase.
  * Incluye **mini-barra jade** con el `%` de vida del aliado, **corte automático al `100%`** para no desperdiciar Ki y destellos periféricos para el jugador curado.

### 2. Señales Rápidas y *Sentir el Ki*
* **3 Señales rápidas sin asignar:** *¡Necesito Semilla del Ermitaño!* (localizado por región), *¡Ayuda, estoy KO!* (funciona estando caído y valida el estado real) y *¡Estoy herido!*.
* **Balizas 3D y HUD direccional:**
  * Doble halo 3D temporal de *Sentir el Ki* y flechas discretas en el borde de la pantalla para aliados en KO (con contador `+N` si hay múltiples caídos) y señales activas.

### 3. Integración Nativa con DragonMineZ
* **Sinergias de combate (`DMZEvent`):**
  * **Barrera Protectora (`BarrierAbsorbEvent`):** confirmación visual y sonora cuando tu barrera absorbe un golpe dirigido a un aliado.
  * **Parry Protector (`PlayerBlockEvent`):** hacer un *Parry* cerca de un compañero restaura `+10%` de *stamina* a ambos (con protección anti-farm en PvP de Party).
  * **Ataque Combinado (`DamageDealtEvent`):** encadenar ataques de Ki o Strike entre dos aliados sobre un mismo objetivo de combate dentro de `2.5` s otorga `+8%` de *stamina* a ambos.
* **World Bosses (`WorldBossManager` y `WorldBossContribution`):**
  * Curar o revivir aliados con Semillas suma contribución real (`HealKind.ALLY`, midiendo la vida realmente recuperada), y levantar aliados registra participación (`touch`).
  * **Tregua cooperativa (`areTruceAllies`):** jugadores que pelean contra el mismo World Boss pueden curarse, rescatarse, pasarse Semillas y recibir señales aunque pertenezcan a Parties distintas.
  * **Alertas tácticas:** aviso y baliza 3D cuando un compañero inicia la reanimación nativa de World Boss (`isCastingRevive`), y alerta discreta si pierde su transformación en plena raid (`FormChangeEvent`).
* **Esferas del Dragón, Radar y Dragones (`DragonSummonedEvent` y `DragonRadarItem`):**
  * **En Party:** aviso exacto al recoger una Esfera con conteo **`X/7`** compartido entre los inventarios de la Party, celebración anti-spam al completar `7/7` indicando el set (**Tierra**, **Namek** o **Daima**), pulso compartido al usar el Radar del Dragón y coordenadas exactas al invocar al dragón.
  * **Fuera de Party (inmersión):** los jugadores que busquen Esferas (llevando Radar o alguna Esfera) reciben **rumores anónimos e imprecisos** de dirección y distancia aproximada (sin revelar nombres); al invocar a un dragón, toda la dimensión recibe un aviso anónimo y un **pulso ambiental en el borde del HUD** con color único por dragón (esmeralda para Shenlong, turquesa para Porunga, dorado para Super Shenlong y carmesí para Porunga de Daima).
* **Sagas y Misiones en Party:** alertas discretas con deduplicación al iniciar, completar o fallar misiones (`QuestStartEvent`, `QuestCompletedEvent`, `QuestFailEvent`).

---

## Pulido Técnico y Estabilidad (`v1.6.0`)

* **Seguridad y Anti-Exploits:** `15` paquetes de red (protocolo `"9"`) protegidos con `TeamworkRateLimiter`, validación en servidor de tiempos de canalización, anti-farm en sinergias y contribución de World Boss, y bloqueo de acciones en pantalla de muerte.
* **Rendimiento y Memoria:** purga periódica cada `600` ticks de todos los mapas temporales y limpieza completa al desconectar jugadores o cerrar el servidor.
* **Audio y Configuración:** `48` opciones configurables en `config/dmz_teamwork-common.toml`, incluyendo `soundVolumeMultiplier` (`0.0`–`1.0`) aplicado al 100% de los sonidos de cliente y servidor, y ritmo anti-solape en la *action bar*.
* **Localización completa en 10 idiomas:**
  * Español de España (`es_es`: *Alubia Mágica*, *Shenron*, *Polunga*).
  * Español de Latinoamérica (`es_cl`, `es_mx`, `es_ar`, `es_uy`, `es_ve`, `es_ec`: *Semilla del Ermitaño*, *Shenlong*, *Porunga*).
  * Portugués (`pt_br`, `pt_pt`: *Semente dos Deuses*, *Shenlong*, *Porunga*).
  * Inglés (`en_us`: *Senzu Bean*, *Shenron*, *Porunga*).

---

## Comandos

* `/dmzteamwork status` — Muestra el estado y bonificadores actuales de curación con Ki según tu raza y clase.
* `/dmzteamwork stats` — Muestra el resumen cooperativo de la sesión para tu Party (rescates, revives, pases atrapados, curaciones de Ki y ataques combinados).

---

## Compilación

1. Coloca `dragonminez-2.2.1.jar` dentro de la carpeta `libs/`.
2. Ejecuta:
   ```bash
   ./gradlew clean build
   ```
   *(En Windows: `.\gradlew.bat clean build`)*
3. El archivo compilado se generará en `build/libs/dmz_teamwork-1.6.0.jar`.
