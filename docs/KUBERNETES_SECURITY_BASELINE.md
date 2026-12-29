# Kubernetes Security Baseline

This document describes the Pod Security, service account, scheduling, and image-signature verification baseline for deploying Agentic Inventory on Kubernetes.

## Namespace labels (Pod Security `restricted`)

Apply the `restricted` Pod Security Admission standard to the target namespace before installing the Helm chart:

```yaml
apiVersion: v1
kind: Namespace
metadata:
  name: smart-inventory
  labels:
    pod-security.kubernetes.io/enforce: restricted
    pod-security.kubernetes.io/audit: restricted
    pod-security.kubernetes.io/warn: restricted
```

## Pod & container baseline (enforced in Helm & CI)

Every Deployment in `infra/helm/smart-inventory/templates/` sets:

- `automountServiceAccountToken: false`
- `securityContext.runAsNonRoot: true` (UID/GID `10001`)
- `securityContext.seccompProfile.type: RuntimeDefault`
- `container.securityContext.allowPrivilegeEscalation: false`
- `container.securityContext.capabilities.drop: ["ALL"]`
- `resources.requests` and `resources.limits`
- `topologySpreadConstraints` (`maxSkew: 1`, `topologyKey: kubernetes.io/hostname`, `whenUnsatisfiable: ScheduleAnyway`)

CI (`helm-validate` in `.github/workflows/ci.yml`) asserts these fields against the rendered `helm template` output.

## Verifying signed images (`cosign`)

Release images built by `.github/workflows/release.yml` are signed with Sigstore Cosign keyless signing. Verify an image manually before rollout:

```bash
cosign verify \
  --certificate-identity-regexp="https://github.com/ervivekumrao/Agentic-inventory/.*" \
  --certificate-oidc-issuer="https://token.actions.githubusercontent.com" \
  ghcr.io/ervivekumrao/agentic-inventory-inventory-service:<tag>
```

### Example Sigstore Policy Controller `ClusterImagePolicy`

```yaml
apiVersion: policy.sigstore.dev/v1beta1
kind: ClusterImagePolicy
metadata:
  name: agentic-inventory-signed-images
spec:
  images:
    - glob: "ghcr.io/ervivekumrao/agentic-inventory-*"
  authorities:
    - keyless:
        url: https://fulcio.sigstore.dev
        identities:
          - issuer: https://token.actions.githubusercontent.com
            subjectRegExp: "^https://github\\.com/ervivekumrao/Agentic-inventory/.*"
```
