# SonnarAPI — Runbook de despliegue en AWS (HU 1 a HU 6)

> Documento para tener una guía de las implementaciones de los servicios de AWS para el reto.  
> En la parte final se especifica lo que se debe detener/eliminar o reiniciar/crear para levantar el servicio.
> Se detienen/eliminan algunos servicios para minimizar los costos de la facturación.

---

### Servicios utilizados

| Servicio | Función dentro del proyecto |
|---|---|
| **Amazon RDS** | Base de datos relacional PostgreSQL administrada. |
| **Amazon ECR** | Registro privado donde se almacena la imagen Docker de SonnarAPI. |
| **Amazon ECS** | Orquesta y ejecuta los contenedores de la API. |
| **AWS Fargate** | Ejecuta las tareas ECS sin administrar servidores EC2. |
| **Application Load Balancer (ALB)** | Distribuye las solicitudes entre las tareas registradas en el Target Group. |
| **Amazon API Gateway** | Expone los endpoints HTTP y enruta las solicitudes hacia la API dentro de la VPC. |
| **VPC Link** | Permite que API Gateway acceda a la integración privada mediante el ALB interno. |
| **Amazon Cognito** | Gestiona la autenticación y emite tokens JWT para los clientes. |
| **AWS Systems Manager Parameter Store** | Almacena parámetros de configuración, como URL y usuario de la base de datos. |
| **AWS Secrets Manager** | Almacena información sensible, como la contraseña de la base de datos. |
| **Amazon CloudWatch** | Recibe logs, métricas y alarmas para observar el comportamiento de la aplicación. |
| **AWS IAM** | Controla los permisos de los servicios y roles que interactúan entre sí. |


---

# HU 1 — Integrar SonarLint en el backend

- Se construyó la API básica con 2 endpoints con conexión a una bd local.
- La integración con sonnar se hizo mediante el plugin de IntelliJ.

---

# HU 2 — Aprovisionar la base de datos relacional con RDS

## 2.1. Crear la instancia RDS

1. Abrir **Amazon RDS → Databases → Create database**.
2. Seleccionar PostgreSQL.
3. Elegir la configuración de desarrollo utilizada para el proyecto.
4. Asignar el identificador `sonnarapi-db`.
5. Configurar usuario maestro `postgres`.
6. Utilizar la VPC del proyecto: `vpc-07b2182542aee797e`.
7. Configurar el acceso de red y el Security Group.
8. Crear la base de datos y esperar a que el estado sea `Available`.

El acceso a la base de datos está controlado por el Security Group asociado a RDS.

## 2.2. Configurar el Security Group de RDS

Ruta: **EC2 → Security Groups → seleccionar el Security Group asociado a RDS**.

Regla de entrada utilizada:

| Tipo | Protocolo | Puerto | Origen |
|---|---|---:|---|
| PostgreSQL | TCP | 5432 | Security Group de ECS: `sg-09b9740eb048f831b` |

## 2.3. Configurar la conexión de la aplicación

La aplicación utiliza estas variables de entorno:

- `DATASOURCE_URL`
- `DATASOURCE_USERNAME`
- `DATASOURCE_PASSWORD`

URL JDBC:

```text
jdbc:postgresql://sonnarapi-db.cbkgqk2c2qm4.us-east-2.rds.amazonaws.com:5432/postgres
```

## 2.4. Validar persistencia

1. Confirmar que RDS esté `Available`.
2. Ejecutar la API con la configuración de conexión correcta.
3. Invocar el endpoint POST para guardar una persona.
4. Invocar el endpoint GET para consultar la persona.
5. Verificar que la información consultada corresponda a la que se guardó.

---

# HU 3 — Desplegar la API

## 3.1. Preparar Docker en el proyecto (local)

Se creó `deployment/Dockerfile` con un build multi-stage: la primera etapa compila el proyecto con JDK 21 y la segunda ejecuta el JAR con JRE 21 y un usuario sin privilegios.

También se creó `.dockerignore`:

```text
.git
.gradle
**/build
.idea
.vscode
*.iml
```

Docker local pa probar:

```powershell
docker build -f deployment/Dockerfile -t sonnarapi:1.0 .
```

## 3.2. Crear el repositorio ECR y publicar la imagen

Configuración:

| Campo | Valor |
|---|---|
| Visibilidad | Private |
| Nombre | `sonnarapi` |
| Región | `us-east-2` |
| URI | `452495438690.dkr.ecr.us-east-2.amazonaws.com/sonnarapi` |

AWS CLI se instaló en Windows y se autenticó con:

```powershell
aws login --region us-east-2
```

Autenticación de Docker contra ECR:

```powershell
aws ecr get-login-password --region us-east-2 | docker login --username AWS --password-stdin 452495438690.dkr.ecr.us-east-2.amazonaws.com
```

Etiquetar y publicar:

```powershell
docker tag sonnarapi:1.0 452495438690.dkr.ecr.us-east-2.amazonaws.com/sonnarapi:1.0
docker push 452495438690.dkr.ecr.us-east-2.amazonaws.com/sonnarapi:1.0
```

## 3.3. Crear el Target Group

Ruta: **EC2 → Target Groups → Create target group**.

| Campo | Valor |
|---|---|
| Target type | IP addresses |
| Nombre | `sonnarapi-tg` |
| Protocolo | HTTP |
| Puerto | `8080` |
| IP address type | IPv4 |
| VPC | `vpc-07b2182542aee797e` |

Health check:

| Campo | Valor |
|---|---|
| Protocolo | HTTP |
| Path | `/actuator/health` |
| Success codes | `200` |

## 3.4. Crear los Security Groups del balanceador y ECS

Se utilizaron estos Security Groups:

| Security Group | ID | Uso |
|---|---|---|
| `sonnarapi-alb-sg` | `sg-05c542d9185b8fdd8` | Tráfico del ALB |
| `sonnarapi-ecs-sg` | `sg-09b9740eb048f831b` | Tráfico de las tareas ECS |
| `sonnarapi-vpclink-sg` | `sg-07209ecdbd9dadc04` | Tráfico del VPC Link |

El Security Group de RDS es independiente de los tres anteriores. Para la instancia `sonnarapi-db` se utilizó `sg-0f0a26ebce76a739f`. Este grupo se configura o selecciona desde RDS y por eso no aparece en la lista de grupos creados para ALB, ECS y VPC Link.

Reglas relevantes:

| Security Group | Dirección | Protocolo / puerto | Origen o destino |
|---|---|---|---|
| VPC Link SG | Salida | TCP 80 | ALB SG |
| ALB SG | Entrada | TCP 80 | VPC Link SG |
| ALB SG | Salida | TCP 8080 | ECS SG |
| ECS SG | Entrada | TCP 8080 | ALB SG |
| RDS SG | Entrada | TCP 5432 | ECS SG |

## 3.5. Crear el Application Load Balancer

Ruta: **EC2 → Load Balancers → Create load balancer → Application Load Balancer**.

Configuración:

| Campo | Valor |
|---|---|
| Nombre | `sonnarapi-alb` |
| Scheme | Internal |
| IP address type | IPv4 |
| VPC | `vpc-07b2182542aee797e` |
| Subnet AZ us-east-2a | `subnet-002aded5c57fddc28` |
| Subnet AZ us-east-2b | `subnet-013f60f961b5b2dd6` |
| Security Group | `sonnarapi-alb-sg` |

Listener:

| Campo | Valor |
|---|---|
| Protocolo | HTTP |
| Puerto | 80 |
| Acción | Forward |
| Target Group | `sonnarapi-tg` |
| Peso | 100 % |

Esperar a que el ALB esté `Active`. Su DNS interno registrado fue:

```text
internal-sonnarapi-alb-37872256.us-east-2.elb.amazonaws.com
```

**Costo:** el ALB genera cargos mientras está provisionado, aunque no tenga tareas registradas ni tráfico. Por eso se contempla eliminarlo cuando el entorno quede detenido.

## 3.6. Crear el cluster ECS

Ruta: **Amazon ECS → Clusters → Create cluster**.

- Nombre: `sonnarapi-cluster`.
- Infraestructura: AWS Fargate.
- Container Insights: deshabilitado para reducir costos durante el ejercicio.

## 3.7. Crear el Task Execution Role

En IAM se utilizó el rol `ecsTaskExecutionRole`, con relación de confianza para `ecs-tasks.amazonaws.com`.

Permisos utilizados:

- `AmazonECSTaskExecutionRolePolicy`, para descargar imágenes de ECR y enviar logs a CloudWatch.
- `AWSSecretsManagerClientReadOnlyAccess`, agregado para permitir recuperar el secreto de la base de datos.

## 3.8. Crear la Task Definition

Ruta: **Amazon ECS → Task Definitions → Create new task definition**.

Configuración utilizada:

| Campo | Valor |
|---|---|
| Familia | `sonnarapi-task` |
| Launch type | Fargate |
| OS / Architecture | Linux / X86_64 |
| CPU | 0.25 vCPU |
| Memoria | 0.5 GB |
| Task Execution Role | `ecsTaskExecutionRole` |
| Container | `sonnarapi-container` |
| Puerto | `8080` |
| Imagen | ECR `sonnarapi:1.0` |

Logs del contenedor:

- Driver: `awslogs`.
- Log group: `/ecs/sonnarapi`.
- Región: `us-east-2`.
- Stream prefix: `ecs`.
- Retención configurada en CloudWatch: 7 días.

## 3.9. Crear el ECS Service

Desde el cluster `sonnarapi-cluster`, crear un servicio:

- Compute: Fargate.
- Task Definition: `sonnarapi-task`.
- Desired count: `1` para mantener una tarea ejecutándose durante las pruebas.
- VPC: `vpc-07b2182542aee797e`.
- Subnets: `subnet-083af7672d2b942db`, `subnet-002aded5c57fddc28` y `subnet-013f60f961b5b2dd6`.
- Security Group: `sonnarapi-ecs-sg`.
- Public IP: habilitada en la configuración utilizada.
- Load balancing: asociar `sonnarapi-alb`, listener HTTP:80 y Target Group `sonnarapi-tg`.
- Container: `sonnarapi-container`, puerto `8080`.

Verificar que la tarea quede `RUNNING` y que el Target Group muestre el destino `Healthy`.

## 3.10. Crear VPC Link e integrar API Gateway con el ALB

Se creó un VPC Link V2:

| Campo | Valor |
|---|---|
| Nombre | `sonnarapi-vpclink` |
| ID | `fsmyab` |
| VPC | `vpc-07b2182542aee797e` |
| Subnets | `subnet-002aded5c57fddc28`, `subnet-013f60f961b5b2dd6` |
| Security Group | `sonnarapi-vpclink-sg` |

Esperar a que el VPC Link esté `Available`.

En API Gateway:

1. Crear una **HTTP API** llamada `sonnarapi-http-api`.
2. Crear una integración privada HTTP mediante el VPC Link.
3. Seleccionar el ALB `sonnarapi-alb` y su listener HTTP:80.
4. Configurar el timeout de integración en 30 segundos.
5. Crear las rutas de la API.
6. Utilizar el stage `$default` con Auto-deploy habilitado.

API creada:

- ID: `cqexw2qvca`.
- URL: `https://cqexw2qvca.execute-api.us-east-2.amazonaws.com`.

Rutas:

| Método | Ruta |
|---|---|
| GET | `/persons/identification-number` |
| POST | `/persons` |

El GET recibe el query parameter `identificationNumber`.

## 3.11. Validar la HU3

1. Confirmar RDS `Available`.
2. Confirmar ECS task `RUNNING`.
3. Confirmar Target Group `Healthy`.
4. Invocar GET y POST mediante API Gateway.
5. Verificar códigos y cuerpos de respuesta.
6. Confirmar que un registro creado con POST puede recuperarse con GET.

---

# HU 4 — Agregar autenticación al sistema con Cognito

## 4.1. Crear el User Pool de Cognito

Ruta: **Amazon Cognito → User Pools → Create user pool**.

Configuración creada:

| Campo | Valor |
|---|---|
| Región | `us-east-2` |
| User Pool ID | `us-east-2_TboQkuYAV` |
| Nombre del pool | `sonnarapi-users` |
| App client | `sonnarapi-client` |
| App Client ID | `4jl7e44taou3t4qt2ipehgdliv` |
| Tipo de cliente | Público, sin client secret |
| Inicio de sesión | Email |

Se mantuvo deshabilitado el autorregistro y se creó un usuario de prueba manualmente.

## 4.2. Configurar el dominio y OAuth

Dominio de Cognito:

```text
https://us-east-2tboqkuyav.auth.us-east-2.amazoncognito.com
```

Issuer URL:

```text
https://cognito-idp.us-east-2.amazonaws.com/us-east-2_TboQkuYAV
```

Configurar el App Client con:

- Authorization Code Grant.
- Proveedor de identidad Cognito User Pool.
- Scopes: `openid`, `email` y `phone` (para las pruebas de Postman se utilizaron `openid email`).
- Callback URL local de prueba: `https://oauth.pstmn.io/v1/callback`.
- Callback local adicional: `http://localhost:3000/callback`, según la configuración inicial.

El usuario de prueba requiere cambio de contraseña temporal durante el primer inicio de sesión.

## 4.3. Crear el JWT Authorizer en API Gateway

Ruta: **API Gateway → APIs → sonnarapi-http-api → Authorization → Manage authorizers**.

Crear un authorizer de tipo JWT:

| Campo | Valor |
|---|---|
| Nombre | `sonnarapi-cognito-authorizer` |
| Identity source | `$request.header.Authorization` |
| Issuer URL | `https://cognito-idp.us-east-2.amazonaws.com/us-east-2_TboQkuYAV` |
| Audience | `4jl7e44taou3t4qt2ipehgdliv` |

Asociar el authorizer a las dos rutas:

- `GET /persons/identification-number`
- `POST /persons`

Guardar los cambios y confirmar que el stage `$default` tenga Auto-deploy habilitado.

## 4.4. Configurar Postman para obtener el token

En la pestaña Authorization:

- Type: OAuth 2.0.
- Grant Type: Authorization Code (With PKCE).
- Callback URL: `https://oauth.pstmn.io/v1/callback`.
- Auth URL: `https://us-east-2tboqkuyav.auth.us-east-2.amazoncognito.com/oauth2/authorize`.
- Access Token URL: `https://us-east-2tboqkuyav.auth.us-east-2.amazoncognito.com/oauth2/token`.
- Client ID: `4jl7e44taou3t4qt2ipehgdliv`.
- Client Secret: vacío.
- PKCE: SHA-256.
- Scope: `openid email`.

Solicitar un token e iniciar sesión con el usuario de prueba.

## 4.5. Validar la HU4

Realizar las siguientes pruebas en ambos endpoints:

| Prueba | Resultado esperado |
|---|---|
| Sin header Authorization | `401 Unauthorized` |
| Token inválido o expirado | `401 Unauthorized` |
| Token válido | La API procesa la solicitud según el endpoint |

---

# HU 5 — Utilizar variables de entorno en el sistema

## 5.1. Crear parámetros en Systems Manager Parameter Store

Ruta: **AWS Systems Manager → Parameter Store → Create parameter**.

Se crearon dos parámetros estándar de tipo `String`:

| Nombre | Tipo | Contenido |
|---|---|---|
| `/sonnarapi/DATASOURCE_URL` | String | URL JDBC de RDS |
| `/sonnarapi/DATASOURCE_USERNAME` | String | `postgres` |

URL JDBC utilizada:

```text
jdbc:postgresql://sonnarapi-db.cbkgqk2c2qm4.us-east-2.rds.amazonaws.com:5432/postgres
```

## 5.2. Mantener la contraseña en Secrets Manager

Ya existía el secreto:

- Nombre: `sonnarapi/db-password`.
- Clave JSON: `DATASOURCE_PASSWORD`.

El secreto contiene la contraseña de conexión a RDS. No copiarla a la definición de tarea como texto plano ni al repositorio.

## 5.3. Dar permisos al Task Execution Role

ECS necesita permiso para recuperar los parámetros al iniciar la tarea.

Ruta: **IAM → Roles → ecsTaskExecutionRole → Add permissions → Create inline policy → JSON**.

Política agregada para Parameter Store:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": ["ssm:GetParameters"],
      "Resource": [
        "arn:aws:ssm:us-east-2:452495438690:parameter/sonnarapi/DATASOURCE_URL",
        "arn:aws:ssm:us-east-2:452495438690:parameter/sonnarapi/DATASOURCE_USERNAME"
      ]
    }
  ]
}
```

Nombre utilizado como referencia: `SonnarApiParameterStoreAccess`.

El rol también debe conservar los permisos necesarios para descargar la imagen de ECR, escribir logs en CloudWatch y recuperar el secreto de Secrets Manager.

## 5.4. Crear una nueva revisión de la Task Definition

Ruta: **Amazon ECS → Task Definitions → sonnarapi-task → Create new revision**.

En el contenedor `sonnarapi-container`, configurar las variables de esta manera:

| Clave | Tipo de valor | Referencia |
|---|---|---|
| `DATASOURCE_URL` | `ValueFrom` | `arn:aws:ssm:us-east-2:452495438690:parameter/sonnarapi/DATASOURCE_URL` |
| `DATASOURCE_USERNAME` | `ValueFrom` | `arn:aws:ssm:us-east-2:452495438690:parameter/sonnarapi/DATASOURCE_USERNAME` |
| `DATASOURCE_PASSWORD` | `ValueFrom` | `arn:aws:secretsmanager:us-east-2:452495438690:secret:sonnarapi/db-password-8fwTkj:DATASOURCE_PASSWORD::` |

## 5.5. Actualizar el servicio ECS

Ruta: **ECS → Clusters → sonnarapi-cluster → Services → sonnarapi-task-service-m4fw4qbd → Update**.

1. Seleccionar la nueva revisión de `sonnarapi-task`.
2. Configurar Desired tasks en `1` para la prueba.
3. Aplicar la actualización o forzar un nuevo despliegue.
4. Esperar a que la tarea quede `RUNNING`.
5. Verificar que el Target Group muestre el destino `Healthy`.

Antes de iniciar la tarea, RDS debe estar en estado `Available`.

## 5.6. Validar la HU5

1. Confirmar que RDS esté `Available`.
2. Confirmar que ECS utilice la nueva revisión.
3. Confirmar que la tarea esté `RUNNING` y el Target Group `Healthy`.
4. Obtener un token válido de Cognito.
5. Ejecutar POST para crear una persona.
6. Ejecutar GET para consultar la persona.
7. Confirmar que la información persiste en RDS.


---

# HU 6 — Configurar logs, métricas y alarmas en CloudWatch

## 6.1. Configurar los logs de la aplicación

El contenedor de ECS envía los logs a CloudWatch mediante el driver `awslogs`.

| Campo | Valor |
|---|---|
| Log group | `/ecs/sonnarapi` |
| Región | `us-east-2` |
| Stream prefix | `ecs` |
| Retención | 7 días |


## 6.2. Crear el filtro de métrica para inicio exitoso

Ruta: **CloudWatch → Log groups → `/ecs/sonnarapi` → Metric filters → Create metric filter**.

Configuración:

| Campo | Valor |
|---|---|
| Filter name | `SonnarApi-Startup-Success` |
| Filter pattern | `"Started MainApplication"` |
| Metric namespace | `SonnarApi/Logs` |
| Metric name | `ApplicationStartupSuccess` |
| Metric value | `1` |
| Default value | `0` |

Este filtro identifica el mensaje que Spring Boot registra cuando termina correctamente el inicio de la aplicación.

## 6.3. Crear la alarma de inicio exitoso

Ruta: **CloudWatch → Alarms → Create alarm**.

Seleccionar la métrica `SonnarApi/Logs → ApplicationStartupSuccess` y configurar:

| Campo | Valor |
|---|---|
| Alarm name | `SonnarApi-Startup-Success-Alarm` |
| Statistic | Sum |
| Period | 1 minute |
| Threshold | Static, mayor o igual que `1` |
| Evaluation periods | 1 |
| Datapoints to alarm | 1 de 1 |
| Missing data | Treat missing data as good |

La alarma cambia a `ALARM` cuando detecta un inicio exitoso durante el periodo evaluado.

## 6.4. Crear el filtro de métrica para errores de conexión

Desde **CloudWatch → Log groups → `/ecs/sonnarapi` → Metric filters**, crear otro filtro:

| Campo | Valor |
|---|---|
| Filter name | `SonnarApi-Startup-Error` |
| Filter pattern | `"Application run failed"` |
| Metric namespace | `SonnarApi/Logs` |
| Metric name | `RDSConnectionErrors` |
| Metric value | `1` |
| Default value | `0` |

Este filtro identifica el mensaje de Spring Boot que aparece cuando falla el inicio de la aplicación. Durante la prueba, el error se produjo porque RDS estaba detenida y la aplicación no pudo establecer la conexión.

## 6.5. Crear la alarma de error de conexión

Crear otra alarma en **CloudWatch → Alarms → Create alarm**, seleccionando `SonnarApi/Logs → RDSConnectionErrors`.

| Campo | Valor |
|---|---|
| Alarm name | `SonnarApi-RDS-Connection-Alarm` |
| Statistic | Sum |
| Period | 1 minute |
| Threshold | Static, mayor o igual que `1` |
| Evaluation periods | 1 |
| Datapoints to alarm | 1 de 1 |
| Missing data | Treat missing data as good |

La alarma cambia a `ALARM` cuando detecta el mensaje `Application run failed`.

## 6.6. Validar las métricas y alarmas

**Prueba de inicio exitoso:**

1. Confirmar que RDS esté `Available`.
2. Configurar el ECS Service con Desired tasks en `1` y forzar un nuevo despliegue.
3. Revisar `/ecs/sonnarapi` y confirmar el mensaje `Started MainApplication`.
4. En CloudWatch → Metrics → Classic metrics, buscar el namespace `SonnarApi/Logs`.
5. Confirmar que la métrica `ApplicationStartupSuccess` registre el evento.
6. En CloudWatch → Alarms → All alarms, revisar `SonnarApi-Startup-Success-Alarm`.

**Prueba de error de conexión:**

1. Detener temporalmente RDS.
2. Configurar Desired tasks en `1` y forzar un nuevo despliegue de ECS.
3. Revisar `/ecs/sonnarapi` y confirmar el mensaje `Application run failed`.
4. Confirmar que la métrica `RDSConnectionErrors` registre el evento.
5. En CloudWatch → Alarms → All alarms, revisar `SonnarApi-RDS-Connection-Alarm`.
6. Al terminar la prueba, configurar Desired tasks en `0` para evitar nuevos intentos de inicio.

---

# Detener recursos para reducir costos

Esta parte es para saber que hacer cuando se termine una sesión de pruebas o se quiera conservar el proyecto sin mantener todos los recursos facturando.

## Recursos que se pueden conservar

| Recurso | Recomendación | Consideración |
|---|---|---|
| API Gateway | Conservar | Se mantienen API, rutas y authorizer. Las solicitudes no funcionarán mientras falte la integración privada. |
| Cognito User Pool | Conservar | Permite seguir obteniendo tokens sin recrear usuarios y configuración. Revisar costos/uso. |
| ECR `sonnarapi` | Conservar | Mantiene la imagen publicada. El almacenamiento puede generar cargos. |
| ECS Cluster y Task Definition | Conservar | No mantienen tareas ejecutándose por sí solos. |
| Parameter Store | Conservar | Mantiene URL y usuario. |
| Secrets Manager | Conservar si se reutilizará RDS | Puede generar cargo por secreto almacenado. |
| CloudWatch Log Group | Conservar con retención de 7 días | Evitar retenciones indefinidas o métricas innecesarias. |
| VPC y Security Groups | Conservar | Por sí solos normalmente no generan el costo relevante de los recursos administrados. |

## Recursos que se deben detener o eliminar

### 1. ECS Service

Cuando no se vaya a utilizar:

1. Ir a ECS → Cluster → Service.
2. Actualizar Desired tasks a `0`.
3. Esperar a que Running tasks sea `0`.

Esto detiene el consumo de cómputo Fargate mientras no haya tareas.

### 2. RDS

Para detener temporalmente:

1. Ir a RDS → Databases → `sonnarapi-db`.
2. Actions → Stop temporarily.
3. Confirmar que quede detenido.

RDS puede reiniciarse automáticamente después del periodo máximo permitido por AWS (hasta 7 días). Mientras esté detenido, el almacenamiento y snapshots siguen generando cargos.

Si se decide eliminar la instancia para evitar el costo de almacenamiento:

1. Crear primero un snapshot manual.
2. Verificar que el snapshot esté disponible.
3. Eliminar la instancia RDS.
4. Conservar el snapshot si se desea recuperar los datos más adelante.

El snapshot también puede generar cargos de almacenamiento. Antes de eliminar, confirmar que se entiende el impacto y que los datos pueden descartarse o recuperarse desde el snapshot.

### 3. Application Load Balancer y Target Group

El ALB es uno de los recursos que más costo continuo generó durante las pruebas. Para dejar de pagar por él cuando no se utilice:

1. Ir a ECS → Clusters → `sonnarapi-cluster` → Services y seleccionar el servicio.
2. Actualizar Desired tasks a `0` y esperar a que Running tasks sea `0`.
3. Revisar en la configuración del servicio la sección **Load balancing**. Allí se confirma si el servicio sigue asociado a `sonnarapi-alb` y `sonnarapi-tg`.
4. Si se va a eliminar el ALB y el Target Group, eliminar también el ECS Service después de escalarlo a cero. Se pueden conservar el cluster y la Task Definition.
5. Eliminar el ALB `sonnarapi-alb` desde EC2 → Load Balancers.
6. Eliminar el Target Group `sonnarapi-tg` desde EC2 → Target Groups, cuando ya no esté asociado a ningún recurso.

**Importante:** Desired tasks en `0` detiene las tareas, pero no elimina la configuración de Load balancing del ECS Service. Si se conserva el servicio, seguirá teniendo registrada la asociación con el Target Group. Para evitar una referencia a recursos que se van a eliminar, la opción más sencilla para este entorno es eliminar el servicio y recrearlo al volver a desplegar.

No basta con dejar el ALB sin tareas: debe eliminarse para detener su costo de aprovisionamiento.

### 4. VPC Link

El VPC Link V2 `sonnarapi-vpclink` también puede generar cargos mientras permanece provisionado.

1. Ir a API Gateway → VPC links.
2. Eliminar `sonnarapi-vpclink` cuando ya no se vaya a utilizar.
3. Conservar la API HTTP y sus rutas.

La integración privada de API Gateway dejará de funcionar hasta crear un nuevo VPC Link y asociarlo a una nueva integración con el ALB.

---

# Volver a desplegar y probar después de eliminar recursos

Esta sección es la guía de reactivación. Se conservaron API Gateway, Cognito, ECR, ECS Cluster, Task Definition, RDS o su snapshot, Parameter Store y Secrets Manager.

### Paso 1. Recuperar RDS

- Si la instancia solo estaba detenida: RDS → Databases → `sonnarapi-db` → Actions → Start.
- Esperar a que el estado sea `Available`.
- Si se eliminó la instancia: restaurar el snapshot y revisar endpoint, puerto, base de datos y Security Group.
- Si el endpoint cambió, actualizar `/sonnarapi/DATASOURCE_URL` en Parameter Store.

### Paso 2. Verificar configuración y permisos

- Confirmar que existen `/sonnarapi/DATASOURCE_URL` y `/sonnarapi/DATASOURCE_USERNAME`.
- Confirmar que existe el secreto `sonnarapi/db-password`.
- Confirmar que `ecsTaskExecutionRole` tenga permisos para `ssm:GetParameters` sobre los dos parámetros y acceso al secreto de Secrets Manager.
- Si se restauró RDS con otra contraseña, actualizar el secreto.

### Paso 3. Recrear el Target Group

Rehacer el paso **3.3 — Crear el Target Group**:

- Nombre: `sonnarapi-tg`.
- Target type: IP addresses.
- Protocolo: HTTP.
- Puerto: 8080.
- Health check: `/actuator/health`, código 200.
- VPC: `vpc-07b2182542aee797e`.

### Paso 4. Recrear el Application Load Balancer

Rehacer el paso **3.5 — Crear el Application Load Balancer**:

- Nombre: `sonnarapi-alb`.
- Scheme: Internal.
- Listener: HTTP:80.
- Asociar el nuevo Target Group `sonnarapi-tg`.
- Usar las subnets `subnet-002aded5c57fddc28` y `subnet-013f60f961b5b2dd6`.
- Asociar `sonnarapi-alb-sg`.

Si se eliminó el Security Group del ALB, recrearlo y restablecer las reglas de comunicación con VPC Link y ECS. Si se conservó, revisar que sus reglas sigan siendo las correctas.

### Paso 5. Recrear VPC Link y configurar la integración privada

Rehacer el paso **3.10 — Crear VPC Link e integrar API Gateway con el ALB**:

1. Crear un nuevo VPC Link V2 llamado `sonnarapi-vpclink`.
2. Utilizar la VPC `vpc-07b2182542aee797e`.
3. Seleccionar las subnets `subnet-002aded5c57fddc28` y `subnet-013f60f961b5b2dd6`.
4. Asociar `sonnarapi-vpclink-sg`.
5. Esperar a que el VPC Link quede `Available`.
6. En API Gateway, crear o actualizar la integración privada para utilizar el nuevo VPC Link, el nuevo ALB y el listener HTTP:80.
7. Verificar que las rutas GET y POST sigan presentes y que conserven el JWT Authorizer de Cognito.

**Nota:** al recrear el VPC Link cambia su identificador. La integración de API Gateway debe apuntar al nuevo recurso; no basta con crear el VPC Link.

### Paso 6. Actualizar reglas de Security Groups

Verificar nuevamente:

| Security Group | Regla necesaria |
|---|---|
| VPC Link SG | Salida TCP 80 hacia ALB SG |
| ALB SG | Entrada TCP 80 desde VPC Link SG |
| ALB SG | Salida TCP 8080 hacia ECS SG |
| ECS SG | Entrada TCP 8080 desde ALB SG |
| RDS SG | Entrada TCP 5432 desde ECS SG |

Si se recrearon Security Groups, sus IDs serán diferentes y las reglas que referencian los IDs anteriores deben actualizarse.

### Paso 7. Levantar ECS

1. Ir a ECS → `sonnarapi-cluster` → Services.
2. Actualizar el servicio `sonnarapi-task-service-m4fw4qbd`.
3. Seleccionar la revisión vigente de `sonnarapi-task`.
4. Configurar Desired tasks en `1`.
5. Forzar un nuevo despliegue si es necesario.
6. Esperar a que la tarea quede `RUNNING`.
7. Verificar que `sonnarapi-tg` registre la tarea y que el Health Check quede `Healthy`.

Como el ECS Service se elimina al retirar el ALB y el Target Group para ahorrar costos, recrearlo y asociarlo al nuevo ALB y Target Group siguiendo el paso **3.9 — Crear el ECS Service**.

### Paso 8. Validación final

1. Obtener un token válido desde Cognito/Postman.
2. Probar GET y POST a través de la URL de API Gateway.
3. Probar que sin token se obtenga `401 Unauthorized`.
4. Crear una persona y consultarla para confirmar persistencia en RDS.
5. Revisar los logs en CloudWatch → Log groups → `/ecs/sonnarapi`.

**Resumen de lo que hay que rehacer si se eliminan los recursos para ahorrar:**

- **Target Group:** repetir paso 3.3.
- **ALB:** repetir paso 3.5.
- **VPC Link e integración privada de API Gateway:** repetir paso 3.10 y actualizar la integración con el nuevo ID del VPC Link y el nuevo ALB.
- **Reglas de Security Groups:** revisar y actualizar las referencias si se recrearon los grupos.
- **ECS Service:** volver a Desired count `1` o recrearlo si se eliminó.
- **RDS:** iniciar la instancia o restaurar el snapshot; si cambia el endpoint, actualizar Parameter Store.
- **Task Definition:** normalmente no se rehace si se conserva la revisión; solo crear otra si cambian referencias, variables o configuración.



Y tengo unas duda, 
en el punto 3.4, creamos 3 security groups, y si, esos son los que estan creados, pero en las reglas relevantes tienes una de RDS SG, pero no lo veo creado, o este es implicito de la rds?
De la parte de detener o eliminar recursos, como puedo Asegurarme de que el servicio ECS ya no dependa del balanceador para operar

## HU 6 — Recursos de observabilidad

- **Log group:** conservar `/ecs/sonnarapi` con retención de 7 días.
- **Metric filters:** `SonnarApi-Startup-Success` y `SonnarApi-Startup-Error`.
- **Métricas:** `ApplicationStartupSuccess` y `RDSConnectionErrors`, dentro del namespace `SonnarApi/Logs`.
- **Alarmas:** `SonnarApi-Startup-Success-Alarm` y `SonnarApi-RDS-Connection-Alarm`.
- Las alarmas se pueden conservar para futuras pruebas. Revisar su estado en CloudWatch → Alarms → All alarms.
