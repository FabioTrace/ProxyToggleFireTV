#requires -Version 5.1
param([Parameter(Mandatory=$true)][string]$Tv)
$ErrorActionPreference = "Stop"

function Run {
  param([string]$File, [string[]]$Arguments)
  $psi = New-Object System.Diagnostics.ProcessStartInfo
  $psi.FileName = $File
  $psi.Arguments = ($Arguments | ForEach-Object { '"' + $_.Replace('"', '\"') + '"' }) -join ' '
  $psi.UseShellExecute = $false
  $psi.CreateNoWindow = $true
  $psi.RedirectStandardOutput = $true
  $psi.RedirectStandardError = $true
  $p = [System.Diagnostics.Process]::Start($psi)
  $output = $p.StandardOutput.ReadToEnd()
  $errorOutput = $p.StandardError.ReadToEnd()
  $p.WaitForExit()
  $result = [PSCustomObject]@{ Code=$p.ExitCode; Output=($output + [Environment]::NewLine + $errorOutput).Trim() }
  $p.Dispose()
  return $result
}
function Check {
  param($Result, [string]$Action)
  if ($Result.Code -ne 0) { throw "$Action falhou: $($Result.Output)" }
}
function Export-Profiles {
  param([string]$Adb, [string]$Device, [string]$Package, [string]$Destination)
  $psi = New-Object System.Diagnostics.ProcessStartInfo
  $psi.FileName = $Adb
  $psi.Arguments = '-s "' + $Device + '" exec-out run-as "' + $Package + '" cat shared_prefs/proxy_profiles.xml'
  $psi.UseShellExecute = $false
  $psi.CreateNoWindow = $true
  $psi.RedirectStandardOutput = $true
  $psi.RedirectStandardError = $true
  $p = [System.Diagnostics.Process]::Start($psi)
  try {
    $stream = [IO.File]::Create($Destination)
    try { $p.StandardOutput.BaseStream.CopyTo($stream) }
    finally { $stream.Dispose() }
    $errorOutput = $p.StandardError.ReadToEnd()
    $p.WaitForExit()
    if ($p.ExitCode -ne 0) { throw "Backup ADB falhou: $errorOutput" }
    if ((Get-Item $Destination).Length -lt 20) { throw "Backup vazio." }
    [xml]([IO.File]::ReadAllText($Destination, [Text.Encoding]::UTF8)) | Out-Null
  } finally { $p.Dispose() }
}

# Remover proxy antigo apenas da sessao atual.
foreach ($n in @("HTTP_PROXY","HTTPS_PROXY","ALL_PROXY","http_proxy","https_proxy","all_proxy")) {
  Remove-Item "Env:$n" -ErrorAction SilentlyContinue
}
$ghCmd = Get-Command gh.exe -ErrorAction SilentlyContinue
if (-not $ghCmd) { throw "Instale e autentique o GitHub CLI (gh)." }
$gh = $ghCmd.Source
$adb = @(
  "C:\ProjectivyBridge-Dependencias\android-sdk\platform-tools\adb.exe",
  "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
  "$env:USERPROFILE\Downloads\platform-tools\adb.exe"
) | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $adb) {
  $adbCmd = Get-Command adb.exe -ErrorAction SilentlyContinue
  if ($adbCmd) { $adb = $adbCmd.Source }
}
if (-not $adb) { throw "ADB nao encontrado." }
$ktCmd = Get-Command keytool.exe -ErrorAction SilentlyContinue
$keytool = if ($ktCmd) { $ktCmd.Source } else { $null }
if (-not $keytool) {
  $candidates = @("$env:JAVA_HOME\bin\keytool.exe", "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe")
  foreach ($base in @("$env:ProgramFiles\Eclipse Adoptium","$env:ProgramFiles\Java","$env:ProgramFiles\Microsoft")) {
    if (Test-Path $base) {
      foreach ($item in @(Get-ChildItem -Path $base -Directory -ErrorAction SilentlyContinue)) {
        $candidates += (Join-Path $item.FullName "bin\keytool.exe")
      }
    }
  }
  $keytool = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not $keytool) { throw "JDK com keytool nao encontrado. Instale o JDK 17." }

$ownerResult = Run $gh @("api","user","--jq",".login")
Check $ownerResult "Identificar usuario GitHub"
$owner = $ownerResult.Output.Trim()
if (!$owner) { throw "Login GitHub vazio." }
$repo = "$owner/ProxyToggleFireTV"
Check (Run $gh @("api","repos/$repo","--jq",".name")) "Verificar repositorio"

$keyDir = Join-Path $env:LOCALAPPDATA "ProxyToggleFireTV\signing"
$backupDir = Join-Path $env:LOCALAPPDATA "ProxyToggleFireTV\backups"
$dlDir = Join-Path $env:TEMP "ProxyToggleFireTV-signed"
New-Item -ItemType Directory -Force -Path $keyDir,$backupDir,$dlDir | Out-Null
$keystore = Join-Path $keyDir "permanent-release.p12"
$passwordFile = Join-Path $keyDir "password.dpapi"
$alias = "proxy-fire-tv"

$oldSecrets = Run $gh @("secret","list","-R",$repo,"--json","name","--jq",".[].name")
Check $oldSecrets "Verificar secrets existentes"
if ((Test-Path $keystore) -xor (Test-Path $passwordFile)) {
  throw "Backup local incompleto. Recupere a chave e a senha, nunca gere outra chave."
}
if (!(Test-Path $keystore) -and ($oldSecrets.Output -match "PROXY_KEYSTORE_B64")) {
  throw "Ja existe chave de assinatura no GitHub. Recupere o backup local antes de continuar."
}
if (Test-Path $keystore) {
  $secure = ConvertTo-SecureString (Get-Content -Raw $passwordFile)
  $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
  try { $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
  finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
} else {
  Write-Host "Gerando chave permanente privada neste computador..." -ForegroundColor Cyan
  $rand = New-Object byte[] 24
  $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
  try { $rng.GetBytes($rand) } finally { $rng.Dispose() }
  $password = [Convert]::ToBase64String($rand)
  Check (Run $keytool @(
    "-genkeypair","-noprompt","-alias",$alias,
    "-keyalg","RSA","-keysize","3072","-validity","10000",
    "-storetype","PKCS12","-keystore",$keystore,
    "-storepass",$password,"-keypass",$password,
    "-dname","CN=Proxy Toggle Fire TV, OU=Android, O=Independent App, C=BR"
  )) "Gerar chave"
  (ConvertTo-SecureString $password -AsPlainText -Force |
    ConvertFrom-SecureString) | Set-Content -Path $passwordFile -Encoding ASCII
}
$certPath = Join-Path $keyDir "cert-temp.der"
$envPath = Join-Path $keyDir "secrets-temp.env"
try {
  Check (Run $keytool @("-exportcert","-alias",$alias,"-storetype","PKCS12",
    "-keystore",$keystore,"-storepass",$password,"-file",$certPath)) "Ler certificado"
  $fingerprint = (Get-FileHash $certPath -Algorithm SHA256).Hash.ToLowerInvariant()
  $encoded = [Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore))
  $envContent = @(
    "PROXY_KEYSTORE_B64=$encoded",
    "PROXY_KEYSTORE_PASSWORD=$password",
    "PROXY_SIGNER_SHA256=$fingerprint"
  ) -join ([Environment]::NewLine)
  [IO.File]::WriteAllText($envPath,$envContent,[Text.Encoding]::ASCII)
  Write-Host "Registrando a chave nos Secrets privados do GitHub..." -ForegroundColor Cyan
  Check (Run $gh @("secret","set","-R",$repo,"--env-file",$envPath)) "Configurar Secrets"
} finally {
  Remove-Item $certPath,$envPath -Force -ErrorAction SilentlyContinue
}

# Reutilize um release assinado existente. Evita novas compilacoes, novas assinaturas
# e consumo desnecessario de Actions. Nao gera outra chave quando ja existe uma.
$existingReleases = Run $gh @(
  "release","list","-R",$repo,"--limit","30",
  "--json","tagName","--jq",'.[].tagName | select(startswith("v1.2.1-build."))'
)
Check $existingReleases "Consultar releases assinados"
$tag = @($existingReleases.Output -split "\r?\n" |
  Where-Object { $_ -match '^v1\.2\.1-build\.\d+$finalName = "ProxyToggleFireTV-v1.2.1.apk"
$bridgeName = "ProxyToggleFireTV-v1.2.1-migration.apk"
Check (Run $gh @("release","download",$tag,"-R",$repo,
  "--pattern","$finalName*","--pattern","$bridgeName*",
  "--dir",$dlDir,"--clobber")) "Baixar APKs"
foreach ($name in @($finalName,$bridgeName)) {
  $file = Join-Path $dlDir $name
  $sum = Join-Path $dlDir "$name.sha256"
  if (!(Test-Path $file) -or !(Test-Path $sum)) { throw "Download incompleto: $name" }
  $expected = [regex]::Match((Get-Content -Raw $sum),'^[a-fA-F0-9]{64}').Value
  if (!$expected -or (Get-FileHash $file -Algorithm SHA256).Hash -ine $expected) {
    throw "Hash invalido: $name"
  }
}

Check (Run $adb @("connect",$Tv)) "Conectar TV"
$state = Run $adb @("-s",$Tv,"get-state")
Check $state "Verificar ADB"
if ($state.Output.Trim() -ne "device") { throw "ADB nao autorizado." }
$maker = Run $adb @("-s",$Tv,"shell","getprop","ro.product.manufacturer")
Check $maker "Verificar modelo"
if ($maker.Output -notmatch "Amazon") { throw "Dispositivo nao identificado como Amazon." }

$pkg = "com.firetv.proxytoggle"
$normalApk = Join-Path $dlDir $finalName
$bridgeApk = Join-Path $dlDir $bridgeName
$installed = Run $adb @("-s",$Tv,"install","-r",$normalApk)

if ($installed.Code -ne 0) {
  if ($installed.Output -notmatch "INSTALL_FAILED_UPDATE_INCOMPATIBLE") {
    throw "Instalacao interrompida sem desinstalar: $($installed.Output)"
  }
  Write-Host "Assinatura antiga identificada. Migracao unica necessaria." -ForegroundColor Yellow
  $backup = $null
  $permission = Run $adb @("-s",$Tv,"shell","run-as",$pkg,"id")
  if ($permission.Code -eq 0) {
    $exists = Run $adb @("-s",$Tv,"shell","run-as",$pkg,"ls",
      "shared_prefs/proxy_profiles.xml")
    if ($exists.Code -eq 0) {
      $backup = Join-Path $backupDir ("profiles-" + (Get-Date -Format "yyyyMMdd-HHmmss") + ".xml")
      Export-Profiles $adb $Tv $pkg $backup
      Write-Host "Perfis salvos no computador: $backup" -ForegroundColor Green
    } else { Write-Host "Nenhum perfil local encontrado." }
  } else {
    Write-Warning "O Fire OS bloqueou o backup dos perfis antigos."
    $answer = Read-Host "Para apagar dados antigos, digite APAGAR. Ou pressione Enter para cancelar"
    if ($answer -cne "APAGAR") {
      throw "Cancelado: aplicativo antigo preservado."
    }
  }
  Check (Run $adb @("-s",$Tv,"uninstall",$pkg)) "Desinstalar assinatura antiga"
  Check (Run $adb @("-s",$Tv,"install",$bridgeApk)) "Instalar migrador"
  if ($backup) {
    $tmpRemote = "/data/local/tmp/proxy-profiles-restore.xml"
    try {
      Check (Run $adb @("-s",$Tv,"push",$backup,$tmpRemote)) "Enviar perfis"
      Check (Run $adb @("-s",$Tv,"shell","chmod","644",$tmpRemote)) "Liberar leitura temporaria"
      Check (Run $adb @("-s",$Tv,"shell","run-as",$pkg,"mkdir","-p","shared_prefs")) "Criar pasta"
      Check (Run $adb @("-s",$Tv,"shell","run-as",$pkg,"cp",$tmpRemote,
        "shared_prefs/proxy_profiles.xml")) "Restaurar perfis"
      Check (Run $adb @("-s",$Tv,"shell","run-as",$pkg,"chmod","600",
        "shared_prefs/proxy_profiles.xml")) "Proteger perfis"
      $verifyPath = "$backup.verify"
      Export-Profiles $adb $Tv $pkg $verifyPath
      if ((Get-FileHash $verifyPath -Algorithm SHA256).Hash -ne
          (Get-FileHash $backup -Algorithm SHA256).Hash) {
        throw "A restauracao nao passou na verificacao. Backup preservado."
      }
      Remove-Item $verifyPath -Force
      Write-Host "Perfis restaurados com sucesso." -ForegroundColor Green
    } finally {
      Run $adb @("-s",$Tv,"shell","rm","-f",$tmpRemote) | Out-Null
    }
  }
  $installed = Run $adb @("-s",$Tv,"install","-r",$normalApk)
}
Check $installed "Instalar APK definitivo"
Check (Run $adb @("-s",$Tv,"shell","pm","grant",$pkg,
  "android.permission.WRITE_SECURE_SETTINGS")) "Conceder permissao"
Check (Run $adb @("-s",$Tv,"shell","am","start","-n",
  "$pkg/.MainActivity")) "Abrir app"
Write-Host "INSTALACAO PERMANENTE CONCLUIDA: versao 1.2.1." -ForegroundColor Green
Write-Host "Atualizacoes futuras preservarao dados usando adb install -r."
Write-Host "Backup da chave (guarde em local seguro): $keystore"
Write-Warning "A senha esta protegida por DPAPI na conta Windows. Guarde copia segura da chave e do meio de recuperacao; nunca publique a chave."
 } |
  Select-Object -First 1)[0]

if ($tag) {
  Write-Host "Reutilizando release permanente ja publicado: $tag" -ForegroundColor Green
} else {
  Write-Host "Ainda nao ha APK assinado; solicitando compilacao unica..." -ForegroundColor Cyan
  $since = [DateTimeOffset]::UtcNow.AddSeconds(-10)
  Check (Run $gh @("workflow","run","build-apk.yml","-R",$repo,"--ref","main")) "Disparar build"
  $runId = $null
  for ($attempt=0; $attempt -lt 8 -and !$runId; $attempt++) {
    Start-Sleep -Seconds 5
    $runs = Run $gh @("run","list","-R",$repo,"--workflow","build-apk.yml",
      "--event","workflow_dispatch","--limit","8","--json","databaseId,createdAt")
    Check $runs "Consultar Actions"
    if ($runs.Output) {
      foreach ($entry in @($runs.Output | ConvertFrom-Json)) {
        if ([DateTimeOffset]::Parse($entry.createdAt) -ge $since) {
          $runId = [string]$entry.databaseId
          break
        }
      }
    }
  }
  if (!$runId) { throw "Build iniciado, mas ID nao localizado no GitHub Actions." }
  Check (Run $gh @("run","watch",$runId,"-R",$repo,"--exit-status","--interval","15")) "Build assinado"
  $num = Run $gh @("run","view",$runId,"-R",$repo,"--json","number","--jq",".number")
  Check $num "Identificar versao"
  $tag = "v1.2.1-build.$($num.Output.Trim())"
}

$finalName = "ProxyToggleFireTV-v1.2.1.apk"
$bridgeName = "ProxyToggleFireTV-v1.2.1-migration.apk"
Check (Run $gh @("release","download",$tag,"-R",$repo,
  "--pattern","$finalName*","--pattern","$bridgeName*",
  "--dir",$dlDir,"--clobber")) "Baixar APKs"
foreach ($name in @($finalName,$bridgeName)) {
  $file = Join-Path $dlDir $name
  $sum = Join-Path $dlDir "$name.sha256"
  if (!(Test-Path $file) -or !(Test-Path $sum)) { throw "Download incompleto: $name" }
  $expected = [regex]::Match((Get-Content -Raw $sum),'^[a-fA-F0-9]{64}').Value
  if (!$expected -or (Get-FileHash $file -Algorithm SHA256).Hash -ine $expected) {
    throw "Hash invalido: $name"
  }
}

Check (Run $adb @("connect",$Tv)) "Conectar TV"
$state = Run $adb @("-s",$Tv,"get-state")
Check $state "Verificar ADB"
if ($state.Output.Trim() -ne "device") { throw "ADB nao autorizado." }
$maker = Run $adb @("-s",$Tv,"shell","getprop","ro.product.manufacturer")
Check $maker "Verificar modelo"
if ($maker.Output -notmatch "Amazon") { throw "Dispositivo nao identificado como Amazon." }

$pkg = "com.firetv.proxytoggle"
$normalApk = Join-Path $dlDir $finalName
$bridgeApk = Join-Path $dlDir $bridgeName
$installed = Run $adb @("-s",$Tv,"install","-r",$normalApk)

if ($installed.Code -ne 0) {
  if ($installed.Output -notmatch "INSTALL_FAILED_UPDATE_INCOMPATIBLE") {
    throw "Instalacao interrompida sem desinstalar: $($installed.Output)"
  }
  Write-Host "Assinatura antiga identificada. Migracao unica necessaria." -ForegroundColor Yellow
  $backup = $null
  $permission = Run $adb @("-s",$Tv,"shell","run-as",$pkg,"id")
  if ($permission.Code -eq 0) {
    $exists = Run $adb @("-s",$Tv,"shell","run-as",$pkg,"ls",
      "shared_prefs/proxy_profiles.xml")
    if ($exists.Code -eq 0) {
      $backup = Join-Path $backupDir ("profiles-" + (Get-Date -Format "yyyyMMdd-HHmmss") + ".xml")
      Export-Profiles $adb $Tv $pkg $backup
      Write-Host "Perfis salvos no computador: $backup" -ForegroundColor Green
    } else { Write-Host "Nenhum perfil local encontrado." }
  } else {
    Write-Warning "O Fire OS bloqueou o backup dos perfis antigos."
    $answer = Read-Host "Para apagar dados antigos, digite APAGAR. Ou pressione Enter para cancelar"
    if ($answer -cne "APAGAR") {
      throw "Cancelado: aplicativo antigo preservado."
    }
  }
  Check (Run $adb @("-s",$Tv,"uninstall",$pkg)) "Desinstalar assinatura antiga"
  Check (Run $adb @("-s",$Tv,"install",$bridgeApk)) "Instalar migrador"
  if ($backup) {
    $tmpRemote = "/data/local/tmp/proxy-profiles-restore.xml"
    try {
      Check (Run $adb @("-s",$Tv,"push",$backup,$tmpRemote)) "Enviar perfis"
      Check (Run $adb @("-s",$Tv,"shell","chmod","644",$tmpRemote)) "Liberar leitura temporaria"
      Check (Run $adb @("-s",$Tv,"shell","run-as",$pkg,"mkdir","-p","shared_prefs")) "Criar pasta"
      Check (Run $adb @("-s",$Tv,"shell","run-as",$pkg,"cp",$tmpRemote,
        "shared_prefs/proxy_profiles.xml")) "Restaurar perfis"
      Check (Run $adb @("-s",$Tv,"shell","run-as",$pkg,"chmod","600",
        "shared_prefs/proxy_profiles.xml")) "Proteger perfis"
      $verifyPath = "$backup.verify"
      Export-Profiles $adb $Tv $pkg $verifyPath
      if ((Get-FileHash $verifyPath -Algorithm SHA256).Hash -ne
          (Get-FileHash $backup -Algorithm SHA256).Hash) {
        throw "A restauracao nao passou na verificacao. Backup preservado."
      }
      Remove-Item $verifyPath -Force
      Write-Host "Perfis restaurados com sucesso." -ForegroundColor Green
    } finally {
      Run $adb @("-s",$Tv,"shell","rm","-f",$tmpRemote) | Out-Null
    }
  }
  $installed = Run $adb @("-s",$Tv,"install","-r",$normalApk)
}
Check $installed "Instalar APK definitivo"
Check (Run $adb @("-s",$Tv,"shell","pm","grant",$pkg,
  "android.permission.WRITE_SECURE_SETTINGS")) "Conceder permissao"
Check (Run $adb @("-s",$Tv,"shell","am","start","-n",
  "$pkg/.MainActivity")) "Abrir app"
Write-Host "INSTALACAO PERMANENTE CONCLUIDA: versao 1.2.1." -ForegroundColor Green
Write-Host "Atualizacoes futuras preservarao dados usando adb install -r."
Write-Host "Backup da chave (guarde em local seguro): $keystore"
Write-Warning "A senha esta protegida por DPAPI na conta Windows. Guarde copia segura da chave e do meio de recuperacao; nunca publique a chave."
