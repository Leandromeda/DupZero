# DupZero

Aplicativo Android moderno (Kotlin + Jetpack Compose + Material 3) para identificar e remover arquivos duplicados com segurança.

## Download do APK

- **Página oficial de Releases (recomendado):** [Releases do DupZero](https://github.com/Leandromeda/DupZero/releases/latest)
- **Download direto (v1.0.2):** [`DupZero-v1.0.2.apk`](https://github.com/Leandromeda/DupZero/releases/download/v1.0.2/DupZero-v1.0.2.apk)

## Recursos

- **Detecção exata em 3 etapas**:
  1. Agrupamento por tamanho exato.
  2. Assinatura parcial rápida via `FileChannel` / `ParcelFileDescriptor` (janelas de início, meio e fim).
  3. Verificação completa via **SHA-256** em streaming (64 KB).
- **Escopo flexível**: `MediaStore` (Fotos, Vídeos, Áudios, Arquivos), pastas personalizadas via **SAF** (`OpenDocumentTree`) e suporte opcional a acesso completo (`MANAGE_EXTERNAL_STORAGE`).
- **Seleção inteligente**: `Manter mais antigo`, `Manter mais recente` ou `Manter pasta principal` (priorizando `DCIM/Camera` antes de `WhatsApp` ou `Download`).
- **Exclusão segura**: confirmação nativa `MediaStore.createDeleteRequest` no Android 11+ e proteção visual caso todas as cópias de um grupo sejam marcadas.

## Build e Testes

```bash
./gradlew testDebugUnitTest assembleRelease
```
