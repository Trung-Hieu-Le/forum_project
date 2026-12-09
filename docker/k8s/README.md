# Kubernetes Sample Manifests

Starting point for deploying forum_project on Kubernetes. For production, prefer managed services (RDS, ElastiCache, OpenSearch, MSK).

## Apply order

```bash
kubectl apply -f namespace.yaml
kubectl -n forum create secret generic forum-env --from-env-file=../.env   # values come from docker/.env
kubectl apply -f backend-deployment.yaml
kubectl apply -f frontend-deployment.yaml
kubectl apply -f ingress.yaml
```

## Before applying

1. Build and push images to your registry. Run from the **repo root** — both Dockerfiles use the
   repo root as build context (they `COPY backend/...` / `COPY frontend/...` and `docker/...`):
   ```bash
   docker build -t your-registry/forum-backend:1.0.0  -f docker/backend/Dockerfile  .
   docker build -t your-registry/forum-frontend:1.0.0 -f docker/frontend/Dockerfile .
   docker push your-registry/forum-backend:1.0.0
   docker push your-registry/forum-frontend:1.0.0
   ```
2. Update image names in deployment YAMLs.
3. Deploy backing services (MySQL, Redis, ES, Kafka) or add manifests for them.
4. Update `forum.example.com` in `ingress.yaml`.
5. Configuration: edit **only** `docker/.env` (the same file compose uses), then re-create the secret
   (`kubectl delete secret forum-env` + the create command above) and restart the backend. For a public
   deployment set `APP_FRONTEND_URL` and `CORS_ALLOWED_ORIGINS` to the HTTPS origin in `.env`
   (e.g. `https://forum.example.com`; register `<origin>/login/oauth2/code/google` for Google sign-in).
   `APP_AUTH_REFRESH_COOKIE_SECURE=true` is fixed in the Deployment.

Full guide: [documentations/deployment.md](../../documentations/deployment.md)
