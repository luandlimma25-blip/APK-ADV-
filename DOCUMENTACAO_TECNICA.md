# APK ADV — Documentação Técnica e Relatório de Auditoria

## Visão Geral
**APK ADV** é um aplicativo Android nativo (Kotlin + Jetpack Compose + Material Design 3) para inspeção de aplicativos instalados, extração de certificados digitais X.509, análise estrutural de APKs e splits, comparação estrita de assinaturas, assinatura real via **Android apksig** e verificação criptográfica pós-assinatura em 6 etapas.

Todo o processamento é **100% local**. Nenhuma chave privada, senha ou arquivo APK é enviado para servidores externos.

## Arquitetura do Projeto
- `core/model/`: Modelos imutáveis (`CertificateInfo`, `InstalledAppInfo`, `ApkAnalysisResult`, `VerificationReport`, `ComparisonResult`, `DiagnosticReport`).
- `core/crypto/`:
  - `CertificateExtractor`: Cálculo real de fingerprints `SHA-256`, `SHA-1` e `MD5`, DN do titular/emissor, validade, serial hex e chave pública.
  - `CertificateComparator`: Comparação criptográfica estrita por **SHA-256 e bytes DER** (bloqueia falsos positivos com mesmo CN/O).
  - `KeystoreManager`: Leitura de keystores **PKCS12** e **JKS** (quando disponível no runtime) e geração local de pares RSA-2048, RSA-4096 e EC P-256 com certificados X.509v3 via **BouncyCastle**.
  - `ApkAnalyzer`: Consulta de apps instalados via `PackageManager` (respeitando `<queries>` no Android 11+), inspeção ZIP estrutural, leitura de blocos **v2/v3/v3.1** no `APK Sig Block 42`, detecção de splits (`base.apk`, ABI, densidade, idioma) e validação **v1–v4** (`.idsig`) via `ApkVerifier` (com piso API 21 para garantir verificação simultânea de v1).
  - `ApkSignerEngine`: Assinatura real com `com.android.tools.build:apksig:9.1.1` em cópia temporária, com **Modo A** (validação estrita do SHA-256 original esperado) e **Modo B** (assinatura personalizada). Arquivos reprovados na verificação pós-assinatura são **imediatamente excluídos do disco**.
  - `DiagnosticsProvider`: Verificação em tempo real do `apksig`, BouncyCastle, formatos KeyStore nativos, versão do Android, permissão de instalação, visibilidade de pacotes, armazenamento livre (`StatFs`) e cache temporário.
- `core/export/ApkExportHelper`: Importação/exportação via SAF (`OpenDocument`, `OpenMultipleDocuments`, `CreateDocument`), sanitização de nomes e confinamento de caminho canônico, compartilhamento via `FileProvider` e abertura do instalador do sistema.
- `data/local/`: Persistência estritamente local via **Room** (histórico, APKs processados e metadados de keystores — **zero senhas salvas**) e **DataStore** (tema, esquemas padrão e limpeza automática).

## Melhorias e Correções Aplicadas na Auditoria Independente
1. **Fluxo `.idsig` (v4)**: substituído o re-import via `Uri.fromFile` por `reanalyzeWithIdsig()` dedicado, sem duplicar APKs temporários e removendo a cópia `.idsig` temporária ao final.
2. **Verificação v1–v4 simultânea**: ajustado o piso de verificação do `ApkVerifier` e geração `apksig` para API 21 quando `v1` está ativo, garantindo validação criptográfica real de `v1`, `v2`, `v3` e `v4` em conjunto.
3. **Leitura de blocos v2/v3 na listagem rápida**: `detectSchemesFast()` agora inspeciona os IDs reais do `APK Sig Block 42` (`0x7109871a` para v2 e `0xf05368c0`/`0x1b93ad61` para v3/v3.1).
4. **Exclusão de saídas não verificadas**: se qualquer etapa da verificação pós-assinatura falhar, o APK e o `.idsig` gerados são apagados imediatamente do armazenamento.
5. **Proteção de senhas em memória**: campos de senha em `SignApkScreen` e `KeystoreManagerScreen` são limpos imediatamente após envio ou troca de keystore; `CharArray`s no `ViewModel` são sobrescritos com `\u0000` em `finally`.
6. **Confinamento de caminhos**: validação de `canonicalPath` em `copyUriToTempFile()` e exclusões do repositório (`processed_apks/` e `keystores/`), além de remoção de sequências `..` em `sanitizeFileName()`.
7. **Exportação `.idsig` e seletor completo do Modo A**: adicionados botões de exportação para arquivos `.idsig` em `SignApkScreen` e `ProcessedFilesScreen`, e substituída a limitação de 3 apps no Modo A por um seletor completo de todos os apps instalados e APKs analisados.
8. **Limpeza automática de cache**: `autoCleanTempFiles` agora executa limpeza real de arquivos temporários obsoletos preservando arquivos ativos, e a limpeza manual remove referências pendentes da UI.

## Permissões e Segurança
- **Sem `QUERY_ALL_PACKAGES`**: usa `<queries>` específicos (`MAIN`/`LAUNCHER`, `ACTION_VIEW` de APK, `OPEN_DOCUMENT`).
- **Sem permissões amplas de armazenamento**: acesso exclusivamente via SAF.
- **`REQUEST_INSTALL_PACKAGES`**: usada apenas para abrir o instalador nativo após checar `canRequestPackageInstalls()`.
- **`android:allowBackup="false"`** e regras de exclusão em `backup_rules.xml` e `data_extraction_rules.xml`.

## Status de Testes
- **Testes unitários JVM e ponta a ponta (13 testes)**: `CryptoAndCertificateTest` (6), `ApkSigningEngineTest` (4), `ApkAdvEndToEndAuditTest` (2 — incluindo fluxo completo de 11 etapas, adulteração de `.idsig`, spoofing de CN/O no Modo A e path traversal), `ExampleUnitTest` (1) — **todos aprovados**.
- **Testes Robolectric (4 testes)**: `ExampleRobolectricTest` — **todos aprovados** (não substituem testes em dispositivo físico).
- **Testes instrumentados em emulador**: *Não executados* (este ambiente de build em nuvem não possui emulador nem ADB).
- **Testes em dispositivo físico**: *Pendentes* (validar em aparelho Android real: instalador nativo, SAF, permissões de instalação e keystores JKS/PKCS12 externos).

## Compilação e Testes
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
