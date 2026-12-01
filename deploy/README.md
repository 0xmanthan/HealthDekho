# Deploying HealthDekho (Elastic Beanstalk behind CloudFront, path /c4)

The app runs as one Spring Boot jar with the React build inside, on Elastic Beanstalk (Java, Corretto 21),
behind the team's CloudFront under `/c4`. The database is the team's shared RDS; its credentials come from
AWS Secrets Manager. Bedrock is called with the instance role. No AWS keys anywhere.

## 1. Build the bundle (Windows, from the repo root)

```powershell
cd backend; .\mvnw.cmd test; cd ..\frontend; npm test; cd ..
powershell -ExecutionPolicy Bypass -File deploy\build-beanstalk.ps1
```

Output: `backend\target\healthdekho-beanstalk.zip` with `healthdekho.jar`, `Procfile` and `.ebextensions\`.
For another sub-path, pass `-BasePath /cN` and change `APP_BASE_PATH` and `HealthCheckPath` in
`deploy\beanstalk\.ebextensions\01-app.config` to match; the script stops if they differ.

## 2. Elastic Beanstalk

Upload the zip. `.ebextensions\01-app.config` already sets `SPRING_PROFILES_ACTIVE=prod`, `SERVER_PORT=5000`,
`AWS_REGION=ap-south-1`, `SECRET_NAME=prod/capstone`, `APP_BASE_PATH=/c4`, `SPRING_SQL_INIT_MODE=never` and the
health check path `/c4/`. Add these under Configuration > Updates, monitoring and logging > Environment properties:

| Property | Value |
|---|---|
| `JWT_SECRET` | 32+ random characters |
| `APP_SHARED_PASSWORD` | the demo password everyone logs in with |
| `STAFF_EMAILS` | staff login emails, comma-separated (optional) |
| `BEDROCK_MODEL_ID` | a model or inference profile ID enabled in Bedrock for ap-south-1 |

## 3. IAM (instance role, e.g. `aws-elasticbeanstalk-ec2-role`)

- `secretsmanager:GetSecretValue` on the `prod/capstone` secret
- `bedrock:InvokeModel` on the model (the Converse API uses this permission)

## 4. CloudFront

- Origin: the Beanstalk environment URL over HTTP, origin path empty.
- Behaviour `/c4/api/*`: all HTTP methods, cache policy CachingDisabled, origin request policy AllViewerExceptHostHeader.
- Behaviour `/c4/*`: the web app.
- After every deploy, invalidate `/c4/*`.

## Never

- Run `schema.sql` / `data.sql` against the shared RDS. The prod profile and `SPRING_SQL_INIT_MODE=never` prevent it.
- Put secrets or AWS keys in this repo or in `.ebextensions`.

## Troubleshooting

| Symptom | Fix |
|---|---|
| Blank page or 404s under `/c4` | `APP_BASE_PATH` (server) and the build's base path must be the same; rebuild with the script |
| Health check red | `HealthCheckPath` must be `/c4/`; check the logs for a start-up error (missing `JWT_SECRET` / `APP_SHARED_PASSWORD`, secret not readable) |
| `Config data resource ... aws-secretsmanager:prod/capstone does not exist` | Wrong `SECRET_NAME`/region, or the instance role lacks `secretsmanager:GetSecretValue` |
| Recommendations return 503 | `BEDROCK_MODEL_ID` not enabled in ap-south-1, or the role lacks `bedrock:InvokeModel` |
| Zip ignored / no `.ebextensions` effect | Build the zip with the script (`tar.exe`), not Compress-Archive |
| `Unable to find a suitable main class` | Run the script again; it always runs `clean package` |
