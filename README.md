# DupZero

Aplicativo Android moderno (Kotlin + Jetpack Compose + Material 3) para identificar e remover arquivos duplicados com segurança.

Desenvolvido por **[Leandromeda](https://github.com/Leandromeda)**.

## Download do APK

- **Página oficial de Releases (recomendado):** [Releases do DupZero](https://github.com/Leandromeda/DupZero/releases/latest)
- **Download direto (v1.0.3):** [`DupZero-v1.0.3.apk`](https://github.com/Leandromeda/DupZero/releases/download/v1.0.3/DupZero-v1.0.3.apk)

## Recursos

- **Permissões completas na inicialização**: solicita automaticamente permissões de mídia/armazenamento e acesso total (`MANAGE_EXTERNAL_STORAGE` no Android 11+) ao abrir o app.
- **Detecção exata em 3 etapas**:
  1. Agrupamento por tamanho exato.
  2. Assinatura parcial rápida via `FileChannel` / `ParcelFileDescriptor` (janelas de início, meio e fim).
  3. Verificação completa via **SHA-256** em streaming (64 KB).
- **Exclusão em lote ou individual**: remova múltiplos arquivos selecionados ou exclua qualquer arquivo individualmente direto da lista de resultados ou da pré-visualização.
- **Escopo flexível**: `MediaStore` (Fotos, Vídeos, Áudios, Arquivos), pastas personalizadas via **SAF** (`OpenDocumentTree`) e varredura completa do armazenamento.
- **Seleção inteligente**: `Manter mais antigo`, `Manter mais recente` ou `Manter pasta principal` (priorizando `DCIM/Camera` antes de `WhatsApp` ou `Download`).
- **Exclusão segura**: confirmação nativa `MediaStore.createDeleteRequest` no Android 11+ e alerta visual caso todas as cópias de um grupo sejam marcadas.

## Build e Testes

```bash
./gradlew testDebugUnitTest assembleRelease
```
