# Onboarding de Clientes Personas Físicas

## Objetivo
Registrar clientes personas físicas, validar su información, crear
automáticamente una cuenta bancaria con saldo inicial, y exponer las
consultas/actualizaciones solicitadas — todo en Postgres, siguiendo la
arquitectura por capas ya usada en el proyecto (`client`/`config`/`entity`/
`exception`/`mapper`/`model`/`repositorys`/`service`/`controller`).

## Diagrama entidad-relación

```mermaid
erDiagram
    CLIENTES ||--o| DOMICILIOS : "tiene"
    CLIENTES ||--o| CUENTAS : "tiene"
    CLIENTES ||--o| LOGINS : "tiene"
    CUENTAS ||--o{ SALDOS : "historial"
    NACIONALIDADES ||--o{ CLIENTES : "catalogo de"
    OCUPACIONES ||--o{ CLIENTES : "catalogo de"
    RANGOS_INGRESO ||--o{ CLIENTES : "catalogo de"

    CLIENTES {
        int id PK
        text nombre
        text segundo_nombre
        text apellido_paterno
        text apellido_materno
        date fecha_nacimiento
        text curp UK
        text rfc UK
        text sexo
        int nacionalidad_id FK
        text estado_civil
        text correo_electronico UK
        text telefono_movil
        text telefono_alternativo
        int ocupacion_id FK
        text empresa
        int rango_ingreso_id FK
        boolean activo
        timestamp fecha_registro
        timestamp fecha_actualizacion
    }

    DOMICILIOS {
        int id PK
        int cliente_id FK
        text calle
        text numero_exterior
        text numero_interior
        text colonia
        text municipio
        text estado
        text codigo_postal
        text pais
    }

    CUENTAS {
        int id PK
        int cliente_id FK
        text numero_cuenta UK
        text estatus
        timestamp fecha_apertura
    }

    SALDOS {
        int id PK
        int cuenta_id FK
        numeric monto
        text tipo_movimiento
        timestamp fecha_movimiento
        text descripcion
    }

    LOGINS {
        int id PK
        int cliente_id FK
        text correo_login "cifrado"
        text nombre_cifrado "cifrado"
        text jwt_token "cifrado"
        text datos_biometricos "cifrado"
        text password_hash "BCrypt, no cifrado"
        boolean sesion_activa
        timestamp fecha_ultimo_acceso
        timestamp fecha_creacion
    }

    NACIONALIDADES {
        int id PK
        text nombre UK
    }

    OCUPACIONES {
        int id PK
        text nombre UK
    }

    RANGOS_INGRESO {
        int id PK
        text descripcion UK
        numeric minimo
        numeric maximo
    }

    CODIGOS_POSTALES {
        int id PK
        text codigo_postal
        text asentamiento
        text tipo_asentamiento
        text municipio
        text estado
        text ciudad
    }
```

`CODIGOS_POSTALES` no tiene FK: `domicilios` guarda el texto de la colonia,
municipio y estado, y el servicio revisa contra este catálogo al registrar.

## Script de creación de base de datos
Migraciones Flyway (`src/main/resources/db/migration/`):
`V4__create_clientes.sql`, `V5__create_domicilios.sql`,
`V6__create_cuentas.sql`, `V7__create_saldos.sql`, `V8__create_logins.sql`,
`V9__add_password_hash_to_logins.sql`,
`V10__create_nacionalidades_catalogo.sql`,
`V16__create_ocupaciones_y_rangos_ingreso.sql`,
`V17__create_codigos_postales.sql`.

## Decisiones de diseño y por qué

### Tipos de datos
- **`TEXT` en vez de `VARCHAR`**: en PostgreSQL no hay diferencia de
  rendimiento entre ambos (documentado oficialmente); `TEXT` + `CHECK` para
  longitudes es la práctica recomendada.
- **Códigos postales, teléfonos, CURP, RFC, número de cuenta → `TEXT`**,
  no numérico: nunca se usan en operaciones aritméticas y pueden llevar
  ceros a la izquierda.
- **`ingreso_mensual` y `monto` → `NUMERIC`**, no `double`: el dinero no debe
  representarse con punto flotante binario (pierde precisión).
- **Campos categóricos** (`sexo`, `estado_civil`, `estatus`, `tipo_movimiento`)
  → `TEXT` + `CHECK constraint` en vez de `ENUM` de Postgres: más simple y
  no requiere `ALTER TYPE` para agregar valores nuevos después.

### Nacionalidad como catálogo (tabla `nacionalidades`), no texto libre
`nacionalidad` empezó como `TEXT NOT NULL` sin ninguna restricción — cualquier
cadena no vacía pasaba. Se normalizó a una tabla catálogo real:
`nacionalidades(id, nombre)`, poblada con los valores más comunes para un
banco mexicano (mexicana, estadounidense, canadiense, etc., más `OTRA` como
comodín), y `clientes` ahora tiene `nacionalidad_id` como FK en vez del
texto. A diferencia de `sexo`/`estado_civil` (un `CHECK` con 2-5 valores
fijos escritos en la restricción), una tabla catálogo aparte tiene sentido
aquí porque la lista es más larga y conceptualmente son "datos", no una
regla de negocio fija — se podrían agregar nacionalidades sin tocar el
esquema.

`ClienteRequest`/`ClienteActualizaRequest` ahora piden `nacionalidadId`
(no el texto); el servicio valida que exista en el catálogo
(`NegocioException` con 404 si no) y lo resuelve antes de
guardar. `ClienteResponse` devuelve ambos: `nacionalidadId` y `nacionalidad`
(el nombre legible), para no obligar al consumidor de la API a hacer un
segundo lookup solo para mostrar el dato. `GET /nacionalidades` expone el
catálogo completo — es público (como `POST /clientes`), porque hace falta
conocer los ids válidos antes de poder registrar un cliente.

### Ocupación, ingreso y código postal desde catálogos (2026-11)
A pedido del profesor, estos datos ya no se escriben libres:

- **Ocupación**: `ocupaciones(id, nombre)` con 51 profesiones y `Otra`. El
  cliente manda `ocupacionId`.
- **Ingreso mensual**: `rangos_ingreso(id, descripcion, minimo, maximo)` en
  rangos de $5,000: "Menos de $10,000", "$10,000 a $15,000", … ,
  "Más de $50,000". El cliente manda `rangoIngresoId`; ya no se guarda el
  monto exacto (`ingreso_mensual` se eliminó). Los clientes que ya existían
  se pasaron al rango que contiene su ingreso y a la ocupación que empieza
  igual que la que escribieron ("Ingeniero" → "Ingeniero(a)"); si no
  coincidía ninguna, quedaron en "Otra".
- **Código postal y colonia**: catálogo oficial de Correos de México
  (SEPOMEX, ~160 mil asentamientos). Para un domicilio en México, el código
  postal debe existir y la colonia debe ser una de las suyas; municipio y
  estado se guardan como vienen en el catálogo, no como los escribió el
  cliente. La comparación ignora mayúsculas, acentos y espacios de sobra
  ("san cristobal" = "San Cristóbal"). Para otro país no se revisa.

  La licencia de Correos de México permite usar el archivo pero no
  distribuirlo, así que **no está en el repositorio**: al arrancar con la
  tabla vacía, el backend lo descarga de la página oficial y lo carga en
  segundo plano (alrededor de 20 segundos). Mientras no termina, el registro
  acepta el domicilio sin revisar y `GET /catalogos/codigos-postales/{cp}`
  responde 503.

### Correo con dominio que exista
`@Email` acepta `ana@empresa` (sin ".com"). Ahora el correo también debe
tener una terminación de 2 o más letras, y al registrarse (o al cambiar de
correo) el backend revisa en el DNS que el dominio exista y reciba correos
(registros MX, o una dirección A/AAAA). Así `ana@gmial.con` se detecta al
registrarse y no cuando el PIN de una compra nunca llega. Si el DNS no
responde, el correo se acepta para no bloquear a nadie.
`CORREO_VERIFICAR_DOMINIO=false` apaga la revisión.

### `saldos` como historial (1:N), no una columna en `cuentas`
Cada movimiento de saldo (apertura, depósito, retiro, ajuste) es una fila
nueva con fecha. El saldo vigente de una cuenta es el último registro
insertado (`findFirstByCuentaIdOrderByIdDesc`), no una columna
desnormalizada — evita inconsistencias entre "el saldo" y "el historial".
Se ordena por id (orden real de inserción) y no por `fecha_movimiento`
para que el resultado no dependa del reloj ni de la zona horaria del
servidor.

### Datos biométricos: `double[]` en Java, `TEXT` cifrado en la base de datos
Los sistemas reales de reconocimiento facial (ej. **MediaPipe
Face Detection/Embedding**, o alternativas como `face_recognition`/FaceNet)
no comparan fotos directamente: generan un vector numérico ("embedding") de
decenas/cientos de posiciones. Por eso el campo se modeló como `double[]`
del lado de Java. Como además debe cifrarse, la columna en Postgres es
`TEXT` (el texto cifrado en Base64) — un valor cifrado deja de ser un
número que Postgres pueda leer como arreglo nativo.
**No se integra ninguna API de reconocimiento facial todavía** (tal como se
indicó explícitamente); el campo queda listo para cuando se implemente.

### Cifrado (tabla `logins`)
AES-256/GCM implementado en Java puro (sin librerías nuevas), vía
`AttributeConverter` de JPA (`AesStringConverter`, `AesDoubleArrayConverter`)
aplicados explícitamente con `@Convert` en cada campo sensible (`correo_login`,
`nombre_cifrado`, `jwt_token`, `datos_biometricos`). La clave se deriva con
PBKDF2 a partir de `security.aes.secret-key` (`application.properties`).

**`sesion_activa` y `fecha_ultimo_acceso` quedan sin cifrar a propósito**:
la tarea programada que cierra sesiones inactivas necesita compararlas
directamente en SQL (`WHERE fecha_ultimo_acceso < ahora - 5 minutos`). Si se
cifraran, habría que traer todas las sesiones activas a memoria y descifrar
una por una para compararlas — mucho menos eficiente.

### JWT
El enunciado pide "una API que proporcione el JWT" — se interpretó como un
endpoint propio (`POST /login`) que **emite** el token (usando la librería
`jjwt`, ya presente en el proyecto), no un servicio externo. De paso se
corrigió un bug preexistente en `build.gradle`: `jjwt-api` estaba declarado
dos veces con versiones distintas (0.12.6 y 0.11.5), y solo existía el
runtime (`jjwt-impl`/`jjwt-jackson`) para la 0.11.5 — si Gradle resolvía la
0.12.6, el JWT habría fallado en tiempo de ejecución por falta de
implementación. Se dejó consistente en 0.11.5.

### El JWT protege la API (no solo se emite)
En una primera versión el JWT se emitía en `POST /login` pero ningún otro
endpoint lo exigía — se podía llamar `GET /clientes` o `DELETE /clientes/{id}`
sin token. Se agregó `spring-boot-starter-security` con:

- **`JwtAuthenticationFilter`** (`security/`): lee el header
  `Authorization: Bearer <token>`, valida la firma/expiración con
  `JwtService`, y además verifica contra la tabla `logins` que
  `sesion_activa = true` **y** que el token coincida con el guardado en
  `jwt_token`. Esto es importante: sin ese segundo chequeo, cerrar sesión
  (`POST /login/{id}/cerrar`) o el auto-logout por inactividad no tendrían
  ningún efecto real sobre la API — el JWT seguiría siendo valido hasta su
  propia expiración aunque la sesión ya estuviera cerrada.
- **`SecurityConfig`** (`config/`): define qué rutas son públicas
  (`POST /clientes` para poder registrarse, `POST /login`, Swagger, y los
  endpoints de las tareas anteriores `/productos`, `/personas*`, que quedan
  fuera de alcance de este enunciado) y cuáles exigen JWT válido
  (`/clientes/**`, `/cuentas/**`, `/login/**` salvo el login mismo).
- Las respuestas 401 usan el mismo formato `{codigo, mensaje}` que el resto
  de la API (`GlobalExceptionHandler`), vía un `AuthenticationEntryPoint`
  personalizado, en vez del 403/HTML por defecto de Spring Security.
- `spring.autoconfigure.exclude` desactiva `UserDetailsServiceAutoConfiguration`:
  sin esto, Spring genera un usuario en memoria con contraseña aleatoria al
  arrancar (para HTTP Basic), que aquí no se usa para nada porque la
  autenticación real es contra `logins`, no contra un `UserDetailsService`.

### Contraseña de login: hash de un solo sentido (BCrypt), no cifrado
`ClienteRequest` ahora exige `password` (mínimo 8 caracteres) al registrar
un cliente. `ClienteServiceImpl.crearCliente()` llama a
`LoginService.registrarCredenciales(cliente, password)`, que guarda en
`logins.password_hash` el resultado de `BCryptPasswordEncoder.encode(...)`
— nunca la contraseña en texto plano.

Este campo **no** pasa por `AesStringConverter` como el resto de la tabla
`logins`. AES es cifrado reversible (se puede descifrar con la clave), y
una contraseña nunca debe poder recuperarse en texto plano — ni siquiera
por quien tiene la clave de cifrado. BCrypt es un hash de un solo sentido:
solo se puede verificar (`passwordEncoder.matches(plano, hash)`), nunca
revertir. Cifrar además el hash con AES no agregaría seguridad real y
complicaría la verificación sin necesidad.

`POST /login` ahora exige `correoElectronico` + `password`. Si el correo no
existe, la contraseña no coincide, o el cliente está dado de baja
(`activo = false`), responde igual (401, `NegocioException`,
mismo mensaje genérico) para no revelar si un correo está registrado ni si
una cuenta en particular está desactivada.

### Inactividad de sesión (5 minutos)
`LoginServiceImpl.cerrarSesionesInactivas()` corre en una tarea programada
(`@Scheduled`, cron configurable en `security.session.check-cron`, cada
minuto por defecto) que busca sesiones activas cuyo último acceso supera
`security.session.inactividad-minutos` (5) y las cierra (`sesion_activa =
false`, borra el JWT).

## Reglas de negocio y validaciones
Todas las validaciones viven en los DTOs `*Request` (Bean Validation), no en
el service — igual que el resto del proyecto:
- Nombre y segundo nombre: `@Size(min = 2, max = 64)`; apellidos:
  `@Size(min = 2, max = 50)`; todos con `@Pattern` (solo letras y espacios).
  Una sola letra ("C") se rechaza.
- Mayoría de edad: anotación personalizada `@EdadMinima(18)` (con
  `@PastOrPresent` para la fecha no futura).
- CURP/RFC: `@Pattern` con la expresión regular oficial.
- Teléfono: `@Pattern` de 10 dígitos exactos.
- Calle: de 3 a 63 caracteres.
- Código postal: de 5 a 10 dígitos; en México además debe existir en el
  catálogo de Correos de México y la colonia debe ser suya (400 si no).
- Ocupación y rango de ingreso: `ocupacionId` y `rangoIngresoId` deben
  existir en su catálogo (400 si no). Deben llegar como número JSON real,
  no como texto (ver "JSON mal formado" abajo).
- Correo: formato con dominio completo y dominio que exista (ver arriba).
- Unicidad de CURP/RFC/correo: se valida en el service (no es posible con
  Bean Validation, requiere consultar la base de datos), lanzando
  `NegocioException` con 409 y el mensaje del campo duplicado, resuelta por
  `GlobalExceptionHandler` — sin `if`, usando `Optional.ifPresent(...)` para
  disparar la excepción.
- Nacionalidad válida: `nacionalidadId` debe existir en el catálogo
  (`NegocioException` con 404 si no) — se valida en el
  service por la misma razón que CURP/RFC/correo (requiere la BD).
- No se permite modificar CURP/RFC/número de cuenta: `ClienteActualizaRequest`
  simplemente no incluye esos campos.

### JSON mal formado: 400 limpio, no un stack trace
Antes, un valor que Jackson no podía convertir al tipo del campo (una fecha
con formato inválido, o un número/booleano mandado entre comillas como
texto) tronaba **antes** de que Bean Validation llegara a correr, y Spring
respondía con su página de error por defecto — stack trace completo,
exponiendo rutas internas del servidor. Dos cambios lo resuelven:

- **`JacksonConfig`**: desactiva la conversión automática de string a
  número/booleano (`"ingresoMensual": "19000"` ya no se acepta como si
  fuera `19000`; debe llegar como número JSON real).
- **`GlobalExceptionHandler.handleJsonNoLegible`**: atrapa
  `HttpMessageNotReadableException` y responde 400 con el mismo formato
  `{codigo, mensaje}` del resto de la API, indicando qué campo vino mal
  cuando Jackson lo sabe decir (ej. `"El campo 'fechaNacimiento' tiene un
  formato invalido: '1999-11/08'"`).

## Excepciones
Hay una sola excepción de negocio para toda la aplicación,
`NegocioException`, que lleva el status HTTP y el mensaje (por ejemplo
`new NegocioException(HttpStatus.NOT_FOUND, "No existe un cliente con id 5")`).
En lugar de una clase por cada error, cada caso se lanza con esta misma
clase, y `GlobalExceptionHandler` la atiende en un solo método
(`handleNegocio`): 409 para duplicados, 404 para no encontrados, 401 para
credenciales inválidas, etc. Los 5xx responden un mensaje genérico para no
exponer detalles internos.

Los demás manejadores de `GlobalExceptionHandler` son para errores que no
lanza el código propio sino Spring o librerías externas: errores de Bean
Validation y JSON mal formado (400), fallas de correo y del proveedor
externo, y un manejador de último recurso para que nunca se devuelva un
stack trace.

## Endpoints
| Método | Endpoint | Descripción | Requiere JWT |
|---|---|---|---|
| POST | `/clientes` | Registra cliente + domicilio + cuenta + saldo inicial | No (hace falta antes de poder loguearse) |
| GET | `/clientes` | Lista todos los clientes | Sí |
| GET | `/clientes/{id}` | Cliente por id | Sí |
| PUT | `/clientes/{id}` | Actualiza datos personales/contacto/domicilio/laborales | Sí |
| DELETE | `/clientes/{id}` | Baja lógica (activo = false) | Sí |
| POST | `/clientes/buscar` | Búsqueda con filtros combinables en el body (`curp`, `rfc`, `correoElectronico`, `numeroCuenta`, `activo`, `fechaRegistroDesde`, `fechaRegistroHasta`); sin coincidencias devuelve lista vacía | Sí |
| POST | `/compras` | Inicia una compra GestoPago y envía el PIN por correo (ver `compras-gestopago.md`) | Sí |
| POST | `/compras/confirmar` | Confirma la compra con el PIN y la ejecuta en GestoPago | Sí |
| GET | `/cuentas/{numeroCuenta}` | Cuenta + saldo actual | Sí |
| GET | `/cuentas/activas` | Cuentas con estatus ACTIVA | Sí |
| GET | `/cuentas/{numeroCuenta}/saldos` | Historial de saldos | Sí |
| POST | `/login` | Verifica correo + contraseña y emite un JWT | No |
| POST | `/login/{clienteId}/cerrar` | Cierra la sesión manualmente | Sí |
| GET | `/nacionalidades` | Catálogo de nacionalidades (id + nombre) | No |
| GET | `/catalogos/ocupaciones` | Catálogo de ocupaciones (id + nombre) | No |
| GET | `/catalogos/rangos-ingreso` | Rangos de ingreso mensual (id, descripción, mínimo, máximo) | No |
| GET | `/catalogos/codigos-postales/{cp}` | Estado, municipio y colonias del código postal. 404 si no existe, 503 si el catálogo aún se está cargando | No |
| POST | `/validaciones/correo` | Body `{"correo": "..."}` → `{"valido": bool, "mensaje": "..."}`. Para avisar mientras se llena el registro | No |

Para probar en Swagger un endpoint que exige JWT: primero `POST /login`,
copiar el valor de `jwt` de la respuesta, y pegarlo en el botón
**Authorize** (candado) con el formato `Bearer <token>`.

## Pruebas unitarias
- `AesEncryptionUtilTest`: cifrado/descifrado de texto y de `double[]`,
  IV aleatorio (dos cifrados del mismo valor no son iguales), valores nulos.
- `EdadMinimaValidatorTest`: casos límite (18 años exactos, un día antes,
  17 años, fecha nula).
- `ClienteServiceImplTest`: alta exitosa (crea domicilio/cuenta/saldo
  inicial y registra credenciales de login), CURP/RFC/correo duplicados,
  cliente no encontrado, baja lógica (no borra físicamente y cierra la
  sesión), cuenta no encontrada.
- `CuentaServiceImplTest`: saldo actual desde el historial, cuenta sin
  movimientos (saldo cero), cuenta no encontrada, historial completo.
- `LoginServiceImplTest`: registro de credenciales (hash BCrypt, sesión
  inactiva), inicio de sesión exitoso, contraseña incorrecta, cliente dado
  de baja, correo no registrado, cierre de sesión, cierre por inactividad.
- `NacionalidadServiceImplTest`: listado completo del catálogo, búsqueda por
  id existente, id inexistente (`NegocioException` con 404).
- `GlobalExceptionHandlerTest`: errores de Bean Validation (400 con todos los
  mensajes), JSON mal formado con campo y valor identificables (400), JSON
  mal formado sin causa reconocible (400 genérico), y el manejador único de
  `NegocioException` (respeta el status de la excepción y no expone el
  mensaje interno en los 5xx).

## Evidencias de pruebas realizadas
Ejecutado contra la API real (Postgres local, `./gradlew bootRun`) el
2026-10-02, con `curl`. Cada petición usa un CURP/RFC/correo generados al
vuelo para no chocar con datos de corridas anteriores.

**1. `GET /clientes/activos` sin token → 401 (ruta protegida, sin credenciales)**
```
{"codigo":401,"mensaje":"Token invalido, ausente o sesion expirada"}
```

**2. `POST /clientes` sin token (pública) → 201, crea cliente + domicilio + cuenta**
```
{"id":3,"nombre":"Ana", ... ,"cuenta":{"id":3,"numeroCuenta":"7877870182","estatus":"ACTIVA", ...,"saldoActual":0}}
```

**3. `GET /clientes/{id}` sin token → 401**
```
{"codigo":401,"mensaje":"Token invalido, ausente o sesion expirada"}
```

**4. `POST /login` con contraseña incorrecta → 401 genérico**
```
{"codigo":401,"mensaje":"Correo o contrasena incorrectos"}
```

**5. `POST /login` correcto → 200, emite JWT**
```
{"jwt":"eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIzIiwi...rf9rBo"}
```

**6. `GET /clientes/{id}` con el JWT del paso 5 → 200**
```
{"id":3,"nombre":"Ana", ... }
```

**7. `GET /cuentas/{numeroCuenta}` con el mismo JWT → 200**
```
{"id":3,"numeroCuenta":"7877870182","estatus":"ACTIVA", ...,"saldoActual":0.00}
```

**8. `GET /clientes/{id}` con un token inventado (`Bearer token.invalido.falso`) → 401**
```
{"codigo":401,"mensaje":"Token invalido, ausente o sesion expirada"}
```

**9. `POST /login/{id}/cerrar` con el JWT válido → 204 (cierra la sesión)**

**10. `GET /clientes/{id}` reusando el MISMO JWT ya cerrado → 401**
```
{"codigo":401,"mensaje":"Token invalido, ausente o sesion expirada"}
```
Confirma que `JwtAuthenticationFilter` valida contra `sesion_activa` en la
BD, no solo la firma/expiración del token — un JWT técnicamente válido pero
de una sesión cerrada ya no sirve.

**11. `DELETE /clientes/{id}` (con un login nuevo) → 204, baja lógica**

**12. `POST /login` del cliente recién dado de baja → 401**
```
{"codigo":401,"mensaje":"Correo o contrasena incorrectos"}
```
Confirma el bloqueo de login para clientes con `activo=false`, con el mismo
mensaje genérico que una contraseña incorrecta (no revela el estado de la
cuenta).

**13. `GET /nacionalidades` sin token (pública) → 200, catálogo completo**
```
[{"id":1,"nombre":"MEXICANA"},{"id":2,"nombre":"ESTADOUNIDENSE"}, ... ,{"id":14,"nombre":"OTRA"}]
```

**14. `POST /clientes` con `nacionalidadId` inexistente (999) → 404**
```
{"codigo":404,"mensaje":"No existe una nacionalidad con id 999"}
```

**15. `POST /clientes` con `nombre` de 1 letra ("C") → 400** (el mínimo es 2 caracteres)
```
{"codigo":1,"mensaje":"Datos no validos{nombre=El nombre debe tener entre 2 y 50 caracteres}"}
```

**16. `POST /clientes` con `fechaNacimiento` mal formada ("1999-11/08") → 400, sin stack trace**
```
{"codigo":400,"mensaje":"El campo 'fechaNacimiento' tiene un formato invalido: '1999-11/08'"}
```

**17. `POST /clientes` con `ingresoMensual` mandado como texto ("19000", entre comillas) → 400**
```
{"codigo":400,"mensaje":"El campo 'ingresoMensual' tiene un valor invalido"}
```
Antes de este fix, Jackson convertía el string silenciosamente a número y
lo aceptaba como si nada; ahora exige que el dato llegue con el tipo JSON
correcto.

**18. El mismo payload del caso 17, pero con `ingresoMensual: 19000` (número real, sin comillas) → 201**
Confirma que el fix no afecta el caso correcto, solo rechaza el mal
formado.

> Nota (2026-11-27): los casos 17 y 18 se hicieron cuando el ingreso era un
> monto libre. Ahora se manda `rangoIngresoId` (catálogo) y la misma regla
> aplica: `"rangoIngresoId": "2"` (texto) se rechaza con 400.

**Pruebas unitarias**: 51 pruebas, `./gradlew test` → `BUILD SUCCESSFUL`
(ver sección "Pruebas unitarias" arriba para el detalle por clase).

## Pendiente / fuera de este alcance
- Integrar de verdad una librería de reconocimiento facial (MediaPipe u
  otra) — el campo ya está listo, pero la integración se deja para cuando
  el profesor lo indique explícitamente.
