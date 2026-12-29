# Proxy Toggle Fire TV — 1.2.2

Aplicativo Android leve para gerenciar perfis HTTP no Fire TV com controle remoto. Sem root, sem servico de fundo. Os perfis sao editados diretamente na TV.

## Assinatura permanente

**Somente o APK release, assinado com uma chave privada persistente, pode ser distribuido apos a configuracao inicial.** O GitHub Actions nao publica APKs debug se a chave permanente nao estiver nos Secrets.

O arquivo tools/Instalar-Permanente.ps1 cria uma chave PKCS12 exclusiva no computador do proprietario, guarda uma senha criptografada pela conta Windows (DPAPI), registra chave/senha/fingerprint apenas nos GitHub Actions Secrets, executa os testes, compila os APKs e instala na TV.

A chave nao e armazenada no repositorio publico. Nunca publique a keystore, senha ou arquivos de configuracao pessoal. Preserve um backup offline da chave e da senha: sem elas nao sera possivel assinar futuras atualizacoes com a mesma identidade.

Requisitos no computador: Windows PowerShell 5.1+, ADB, JDK 17 (keytool), GitHub CLI (gh) autenticado. Conexao direta ao GitHub.

Exemplo generico:

    powershell -NoProfile -ExecutionPolicy Bypass -File .\Instalar-Permanente.ps1 -Tv "IP_DA_TV:5555"

O script fica em tools/Instalar-Permanente.ps1 e deve ser baixado e revisado antes da execucao. Configure um IP real apenas no seu computador.

## Migracao unica da assinatura antiga

Os APKs 1.0.0, 1.1.0 e 1.2.0 foram gerados com chaves debug variaveis. **Nao e possivel atualizar esses APKs mantendo a assinatura sem ter a chave privada antiga.**

Quando necessario, o instalador:
1. Baixa e verifica os dois APKs com a MESMA assinatura permanente.
2. Tenta exportar o arquivo de perfis via ADB run-as, somente se a versao antiga for depuravel.
3. Se nao conseguir acessar os dados, interrompe e pede consentimento explicito antes de apaga-los.
4. Desinstala somente a versao com a assinatura incompatível.
5. Instala temporariamente o APK migration (assinatura permanente e debuggable), restaura e verifica o arquivo de perfis.
6. Instala por cima o APK final release (mesma assinatura, nao debuggable) e concede WRITE_SECURE_SETTINGS via ADB.

Depois disso, novas versoes release assinadas com a mesma chave usam adb install -r e preservam os dados. O APK migration serve exclusivamente para esta etapa inicial e nao deve ser usado permanentemente.

## Desativacao verificavel (1.2.2)

Na desativacao global, o app atualiza o valor legado http_proxy para :0
(para sinalizar ao Fire OS) e depois limpa sem condicoes de perfil as
chaves global_http_proxy_host, global_http_proxy_port,
global_http_proxy_exclusion_list e global_proxy_pac_url.

O status so exibe **Desativado** se **todas** as configuracoes
globais estiverem limpas e ConnectivityManager.getDefaultProxy()
nao identificar proxy efetivo. Caso a rede Wi-Fi, um PAC ou cache do
servico mantenha um proxy, aparece "Proxy ainda ativo" ou "Nao verificado".
Esta leitura nao prova que processos que ignoram ou mantem conexoes
proprias tenham deixado de usar um proxy. Em caso de proxy configurado
na propria rede Wi-Fi, altere as configuracoes dessa rede; nao ha
permissao para apagar esse ajuste diretamente pelo app comum.

Foi acrescentada a acao dedicada "Desativar proxy global", independente
do perfil selecionado. Nao reinicia a rede nem encerra outros aplicativos.

Atualize a partir da 1.2.1 com o APK final assinado em Releases,
usando adb install -r. Perfis e permissoes da instalacao assinada
permanecem preservados. **Nao execute o instalador de migracao 1.2.1
para atualizar a partir da 1.2.1.**

## Recursos

- Painel do perfil e botao para alternar, com limpeza global independente e estado verificado.
- Foco visivel por D-Pad.
- Ate seis perfis de IP/dominio e porta, salvos apenas no dispositivo.
- Confirmacao antes de substituir proxy nao gerenciado.
- Nenhum proxy, senha ou endereco real embutido no APK.
- Backup Android do aplicativo desativado.

## Limites

As configuracoes globais do Android nao suportam usuario e senha diretamente; proxies autenticados exigem outra arquitetura. Gravar a configuracao no Fire OS nao prova que todos os aplicativos enviam trafego pelo proxy.

## Build

Android Gradle Plugin 8.6.1, Kotlin 2.0.21, Gradle 8.7, JDK 17, compileSdk 35, minSdk 22, targetSdk 28.

Este aplicativo e distribuido por ADB, nao pelo Google Play. O lint desativa somente `ExpiredTargetSdkVersion`, pois o targetSdk 28 mantem a compatibilidade atual com Fire OS. Os demais avisos e verificacoes de lint permanecem habilitados.

Os testes sao executados em todos os builds. Sem os tres Secrets PROXY_KEYSTORE_B64, PROXY_KEYSTORE_PASSWORD e PROXY_SIGNER_SHA256, nao ha release, para impedir publicacao com assinatura temporaria.

O APK release e conferido por certificado SHA-256 antes da publicacao. A variante de migracao da 1.2.1 nao e mais compilada nas atualizacoes comuns. A branch main e mantida como snapshot de autoria generica; caches e clones externos nao sao apagados pela reescrita.

O projeto nao distribui nem solicita credenciais de proxy HTTP.
