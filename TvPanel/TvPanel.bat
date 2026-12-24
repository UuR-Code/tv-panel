<# :
@echo off
setlocal
set "TVP=%~dp0"
powershell -NoProfile -STA -ExecutionPolicy Bypass -Command "iex ([IO.File]::ReadAllText('%~f0'))"
exit /b
#>
# TvPanel - Android TV yönetim paneli (tek dosya: .bat + PowerShell + WinForms)
# Hiçbir şeyi sessizce silmez: her işlem onay ister, journal.csv'ye yazılır ve geri alınabilir.
$ErrorActionPreference = 'Continue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
[System.Windows.Forms.Application]::EnableVisualStyles()

$Base = if ($env:TVP) { $env:TVP.TrimEnd('\') } else { (Get-Location).Path }
$Data = Join-Path $Base 'data'
$Backups = Join-Path $Data 'backups'
New-Item -ItemType Directory -Force $Data, $Backups | Out-Null
$LogFile = Join-Path $Data 'tvpanel.log'
$Journal = Join-Path $Data 'journal.csv'
$LastTv = Join-Path $Data 'last-tv.txt'
$StockHome = 'com.google.android.leanbacklauncher'
$LtvPkg = 'com.leanbitlab.ltvL'
$Refuse = '^(android|com\.android\.systemui|com\.android\.tv\.settings|com\.android\.shell|com\.android\.providers\..+|com\.android\.inputdevices|com\.android\.keychain|com\.google\.android\.packageinstaller|com\.google\.android\.gms|com\.google\.android\.gsf|com\.sony\.dtv\.tvplayer|com\.sony\.dtv\.systemapp)$'

$Presets = [ordered]@{
  'Sony BRAVIA 2015 temizliği (40 paket)' = @(
    'tv.samba.ssm','com.qterics.da.product','com.sony.dtv.sonyselect','com.sony.dtv.recommendationservice',
    'com.sony.dtv.watchtvrecommendation','com.sony.dtv.woprecommendation','com.sony.dtv.irbrecommendation',
    'com.sony.dtv.networkrecommendation','com.sony.dtv.sonyshelf','com.sony.dtv.shopsettings','com.sony.dtv.demomode',
    'com.google.android.feedback','com.google.android.tv.bugreportsender','com.google.android.partnersetup',
    'com.google.android.music','com.google.android.videos','com.google.android.play.games',
    'com.google.android.inputmethod.japanese','com.opera.sdk.example','com.sony.dtv.da.service',
    'com.sony.dtv.b2b.hotelmode','com.sony.dtv.b2b.importexport','com.sony.dtv.b2b.noderuntime',
    'com.sony.dtv.b2b.noderuntime.normal','com.sony.dtv.b2b.noderuntime.privilege','com.sony.dtv.b2b.prosettings',
    'com.sony.dtv.b2b.rs232csupport','com.sony.dtv.b2b.vendorprotocol','com.sony.dtv.youview','com.youview.tv.servicehost',
    'com.sony.dtv.hbbtvlauncher','com.sony.dtv.osat.album','com.sony.dtv.osat.music','com.sony.dtv.osat.video',
    'com.sony.dtv.customersupport','com.sony.dtv.smarthelp','com.sony.dtv.imanual','com.amazon.aiv.eu',
    'com.amazon.amazonvideo.livingroom','com.google.android.backdrop')
}

$script:Adb = $null; $script:Dev = $null; $script:LogBox = $null; $script:Found = @(); $script:Pkgs = @()
$script:Checked = New-Object 'System.Collections.Generic.HashSet[string]'; $script:Filling = $false

function Write-Log($m) {
  $l = '{0:HH:mm:ss}  {1}' -f (Get-Date), $m
  Add-Content -Path $LogFile -Value $l -Encoding UTF8
  if ($script:LogBox) { $script:LogBox.AppendText($l + "`r`n") }
}
function Confirm-Box($t) { [System.Windows.Forms.MessageBox]::Show($t, 'TvPanel', 'YesNo', 'Question') -eq 'Yes' }
function Info-Box($t) { [void][System.Windows.Forms.MessageBox]::Show($t, 'TvPanel', 'OK', 'Information') }
function Test-Conn { if (-not $script:Dev) { Info-Box "Önce TV'ye bağlanın."; return $false }; return $true }

function Initialize-Adb {
  $local = Join-Path $Data 'platform-tools\adb.exe'
  if (Test-Path $local) { $script:Adb = $local; return $true }
  $c = Get-Command adb -ErrorAction SilentlyContinue
  if ($c) { $script:Adb = $c.Source; return $true }
  if (-not (Confirm-Box "ADB bulunamadı.`nResmî Android platform-tools (~8 MB, dl.google.com) indirilip '$Data' klasörüne açılsın mı?")) { return $false }
  try {
    $zip = Join-Path $Data 'pt.zip'
    Write-Log 'platform-tools indiriliyor...'
    Invoke-WebRequest 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip -UseBasicParsing
    Expand-Archive $zip -DestinationPath $Data -Force
    Remove-Item $zip
    if (Test-Path $local) { $script:Adb = $local; Write-Log 'ADB hazır.'; return $true }
  } catch { Write-Log "İndirme hatası: $_" }
  return $false
}

function Invoke-Adb([string[]]$a, [switch]$NoDev) {
  if (-not $script:Adb) { return 'ADB yok' }
  $full = if ($NoDev -or -not $script:Dev) { $a } else { @('-s', $script:Dev) + $a }
  $o = & $script:Adb @full 2>&1 | ForEach-Object { "$_" }
  return (($o -join "`n").Trim())
}
function Sh([string]$cmd) { Invoke-Adb @('shell', $cmd) }

function Get-ScanPrefixes([string[]]$Extra) {
  $mine = @(Get-NetIPConfiguration | Where-Object { $_.IPv4Address -and $_.NetAdapter.Status -eq 'Up' -and $_.InterfaceAlias -notmatch 'vEthernet|WSL|VirtualBox|VMware|Hyper-V|Loopback' } |
    ForEach-Object { $_.IPv4Address } | ForEach-Object { $_.IPAddress } | Where-Object { $_ -match '^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)' })
  $pre = @($mine | ForEach-Object { ($_ -split '\.')[0..2] -join '.' }) + @($Extra | Where-Object { $_ -match '^\d{1,3}\.\d{1,3}\.\d{1,3}$' })
  return @{ Prefixes = @($pre | Select-Object -Unique); Mine = $mine }
}
function Find-Tvs([string[]]$Extra) {
  $sp = Get-ScanPrefixes $Extra
  if (-not $sp.Prefixes) { return @() }
  $jobs = @()
  foreach ($pre in $sp.Prefixes) {
    foreach ($i in 1..254) {
      $ip = "$pre.$i"; if ($sp.Mine -contains $ip) { continue }
      foreach ($p in 5555, 8008) {
        $c = New-Object Net.Sockets.TcpClient
        $jobs += [pscustomobject]@{ Ip = $ip; Port = $p; C = $c; H = $c.BeginConnect($ip, $p, $null, $null) }
      }
    }
  }
  Start-Sleep -Milliseconds 1600
  $hits = @{}
  foreach ($j in $jobs) {
    if ($j.H.IsCompleted) { try { $j.C.EndConnect($j.H); if (-not $hits[$j.Ip]) { $hits[$j.Ip] = @{} }; $hits[$j.Ip][$j.Port] = $true } catch {} }
    $j.C.Close()
  }
  $out = @()
  foreach ($ip in ($hits.Keys | Sort-Object { [version]$_ })) {
    $name = 'Android cihaz'
    if ($hits[$ip][8008]) { try { $name = (Invoke-RestMethod "http://${ip}:8008/setup/eureka_info?params=name" -TimeoutSec 2).name } catch {} }
    $out += [pscustomobject]@{ Ip = $ip; Name = $name; Adb = [bool]$hits[$ip][5555] }
  }
  return $out
}

function Connect-Tv([string]$ip, [switch]$Silent) {
  if ($ip -notmatch '^\d{1,3}(\.\d{1,3}){3}$') { if (-not $Silent) { Info-Box 'Geçerli bir IP girin.' }; return $false }
  $r = Invoke-Adb @('connect', "${ip}:5555") -NoDev
  Write-Log $r
  Start-Sleep -Milliseconds 800
  $st = Invoke-Adb @('-s', "${ip}:5555", 'get-state') -NoDev
  if ($st -eq 'device') { $script:Dev = "${ip}:5555"; Set-Content $LastTv $ip; return $true }
  if (-not $Silent) {
    if ($st -match 'unauthorized' -or $r -match 'authenticate') { Info-Box "TV'de 'USB hata ayıklamaya izin verilsin mi?' penceresini onaylayın ('Her zaman izin ver' kutusunu işaretleyin), sonra tekrar Bağlan'a basın." }
    else { Info-Box "Bağlanılamadı.`nTV'de Geliştirici seçenekleri > USB/ADB hata ayıklama açık mı? TV açık mı?" }
  }
  return $false
}

function Get-Packages {
  $parse = { param($t) @($t -split "`n" | ForEach-Object { ($_ -replace '^package:', '').Trim() } | Where-Object { $_ }) }
  $all = & $parse (Sh 'pm list packages'); $dis = & $parse (Sh 'pm list packages -d'); $usr = & $parse (Sh 'pm list packages -3')
  $script:Pkgs = @($all | Sort-Object | ForEach-Object { [pscustomobject]@{ Pkg = $_; Disabled = ($dis -contains $_); User = ($usr -contains $_) } })
}

function Save-Backup {
  $f = Join-Path $Backups ('{0}-{1:yyyyMMdd-HHmmss}.txt' -f ($script:Dev -replace ':', '_'), (Get-Date))
  $e = Sh 'pm list packages -e'; $d = Sh 'pm list packages -d'
  Set-Content $f ("# AÇIK`n$e`n# KAPALI`n$d") -Encoding UTF8
  Write-Log "Yedek: $f"
}

function Invoke-PkgBatch($pkgs, [string]$action) {
  Save-Backup
  $batch = Get-Date -Format 'yyyyMMddHHmmss'
  foreach ($p in $pkgs) {
    if ($p -notmatch '^[A-Za-z0-9_.]+$') { Write-Log "Atlandı (geçersiz ad): $p"; continue }
    if ($action -eq 'disable' -and $p -match $Refuse) { Write-Log "Atlandı (korumalı paket): $p"; continue }
    $cmd = switch ($action) { 'disable' { "pm disable-user --user 0 $p" } 'enable' { "pm enable $p" } 'uninstall' { "pm uninstall $p" } }
    $r = Sh $cmd
    Write-Log "$action $p -> $r"
    if ($r -match 'disabled-user|enabled|Success') { Add-Content $Journal "$batch,$($script:Dev),$action,$p" -Encoding UTF8 }
    [System.Windows.Forms.Application]::DoEvents()
  }
}

function Undo-LastBatch {
  if (-not (Test-Path $Journal)) { Info-Box 'Kayıt yok.'; return }
  $rows = @(Get-Content $Journal | ForEach-Object { $f = $_ -split ',', 4; [pscustomobject]@{ B = $f[0]; D = $f[1]; A = $f[2]; P = $f[3] } } |
    Where-Object { $_.D -eq $script:Dev -and $_.A -ne 'uninstall' })
  if (-not $rows) { Info-Box 'Geri alınacak işlem yok.'; return }
  $last = ($rows | Select-Object -Last 1).B
  $set = @($rows | Where-Object { $_.B -eq $last })
  $toEnable = @($set | Where-Object { $_.A -eq 'disable' } | ForEach-Object { $_.P })
  $toDisable = @($set | Where-Object { $_.A -eq 'enable' } | ForEach-Object { $_.P })
  if (-not (Confirm-Box "Son işlem geri alınacak: $($toEnable.Count) paket açılacak, $($toDisable.Count) paket kapatılacak.`n(Kaldırılan uygulamalar geri alınamaz. Tekrar basarsanız geri alma da geri alınır.)`nDevam?")) { return }
  if ($toEnable) { Invoke-PkgBatch $toEnable 'enable' }
  if ($toDisable) { Invoke-PkgBatch $toDisable 'disable' }
}

function Get-Info {
  $g = { param($k) Sh "getprop $k" }
  $homePkg = [regex]::Match((Sh 'cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.HOME'), 'packageName=(\S+)').Groups[1].Value
  $n = { param($c) @((Sh $c) -split "`n" | Where-Object { $_ }).Count }
  @(
    "Bağlı cihaz   : $($script:Dev)",
    "Model         : $(& $g 'ro.product.model')  ($(& $g 'ro.product.manufacturer'))",
    "Android       : $(& $g 'ro.build.version.release')  (API $(& $g 'ro.build.version.sdk'))",
    "İşlemci (ABI) : $(& $g 'ro.product.cpu.abi')",
    "Yazılım       : $(& $g 'ro.build.fingerprint')",
    "Ana ekran     : $homePkg",
    "Paketler      : $(& $n 'pm list packages') toplam, $(& $n 'pm list packages -d') kapalı, $(& $n 'pm list packages -3') sonradan yüklenen"
  ) -join "`r`n"
}

function Install-Apk([string]$path) {
  Write-Log "Kuruluyor: $path"
  $r = Invoke-Adb @('install', '-r', $path)
  Write-Log $r
  if ($r -match 'Success') { Info-Box 'Kurulum başarılı.' } else { Info-Box "Kurulum başarısız:`n$r" }
}

function Install-Ltv {
  $abi = Sh 'getprop ro.product.cpu.abi'
  $want = if ($abi -match 'arm64') { 'arm64-v8a' } elseif ($abi -match 'armeabi') { 'armeabi-v7a' } else { 'universal' }
  try { $rel = Invoke-RestMethod 'https://api.github.com/repos/leanbitlab-org/LtvLauncher/releases/latest' -Headers @{ 'User-Agent' = 'TvPanel' } -TimeoutSec 20 }
  catch { Info-Box "Sürüm bilgisi alınamadı: $_"; return }
  $a = $rel.assets | Where-Object { $_.name -like "*$want*.apk" } | Select-Object -First 1
  if (-not $a) { Info-Box "Uygun APK bulunamadı ($want)."; return }
  if (-not (Confirm-Box "İndirilecek: $($a.name) ($([math]::Round($a.size / 1MB, 1)) MB)`nKaynak: github.com/leanbitlab-org/LtvLauncher ($($rel.tag_name))`nİndirilip TV'ye kurulsun mu?")) { return }
  $dl = Join-Path $Data 'downloads'; New-Item -ItemType Directory -Force $dl | Out-Null
  $f = Join-Path $dl $a.name
  Write-Log "İndiriliyor: $($a.browser_download_url)"
  Invoke-WebRequest $a.browser_download_url -OutFile $f -UseBasicParsing
  Install-Apk $f
}

$KnownStock = 'com.google.android.leanbacklauncher', 'com.google.android.tvlauncher', 'com.google.android.apps.tv.launcherx'
function Get-HomePkgs {
  $o = Sh 'cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME'
  return @([regex]::Matches($o, 'packageName=(\S+)') | ForEach-Object { $_.Groups[1].Value } | Select-Object -Unique)
}
function Get-CurrentHome {
  return [regex]::Match((Sh 'cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.HOME'), 'packageName=(\S+)').Groups[1].Value
}
function Get-StockHome {
  $skip = $LtvPkg, 'com.android.tv.settings', 'android'
  $cur = Get-CurrentHome
  if ($cur -and ($skip -notcontains $cur)) { return @($cur) }
  return @(Get-HomePkgs | Where-Object { $skip -notcontains $_ })
}

function Select-Item([string]$title, [string[]]$items) {
  $f = New-Object Windows.Forms.Form; $f.Text = $title; $f.Size = New-Object Drawing.Size(700, 380); $f.StartPosition = 'CenterParent'
  $l = New-Object Windows.Forms.ListBox; $l.Dock = 'Top'; $l.Height = 290; foreach ($i in $items) { [void]$l.Items.Add($i) }; $l.SelectedIndex = 0
  $ok = New-Object Windows.Forms.Button; $ok.Text = 'Seç'; $ok.DialogResult = 'OK'; $ok.Location = New-Object Drawing.Point(10, 300)
  $no = New-Object Windows.Forms.Button; $no.Text = 'Vazgeç'; $no.DialogResult = 'Cancel'; $no.Location = New-Object Drawing.Point(100, 300)
  $f.Controls.AddRange(@($l, $ok, $no)); $f.AcceptButton = $ok; $f.CancelButton = $no
  if ($f.ShowDialog() -eq 'OK' -and $l.SelectedIndex -ge 0) { return [string]$l.SelectedItem }
  return $null
}

function Set-LtvHome {
  if (-not (Sh "pm list packages $LtvPkg")) { Info-Box "LtvLauncher TV'de kurulu değil. Önce 'LtvLauncher'ı indir ve kur' düğmesini kullanın."; return }
  $c = @(Get-StockHome)
  if (-not $c) { Info-Box 'Kapatılacak başka bir ana ekran bulunamadı (LtvLauncher zaten tek ana ekran olabilir).'; return }
  $stock = if ($c.Count -eq 1) { $c[0] } else { Select-Item 'Hangi ana ekran kapatılsın?' $c }
  if (-not $stock) { return }
  if (-not (Confirm-Box "Eski ana ekran ($stock) KAPATILACAK (silinmez) ve Home tuşu LtvLauncher'ı açacak.`nSonradan 'Eski ana ekranı geri getir' ile geri alınır. Devam?")) { return }
  Invoke-PkgBatch @($stock) 'disable'
  Set-Content (Join-Path $Data ('stock-home-{0}.txt' -f ($script:Dev -replace ':', '_'))) $stock
  [void](Sh 'input keyevent KEYCODE_HOME')
}

function Restore-StockHome {
  $saved = Join-Path $Data ('stock-home-{0}.txt' -f ($script:Dev -replace ':', '_'))
  $dis = @((Sh 'pm list packages -d') -split "`n" | ForEach-Object { ($_ -replace '^package:', '').Trim() })
  $c = @(); if (Test-Path $saved) { $c += (Get-Content $saved -Raw).Trim() }; $c += $KnownStock
  $c = @($c | Where-Object { $_ -and ($dis -contains $_) } | Select-Object -Unique)
  if (-not $c) { Info-Box 'Kapatılmış bir ana ekran paketi bulunamadı (zaten açık olabilir).'; return }
  $pick = if ($c.Count -eq 1) { $c[0] } else { Select-Item 'Hangi ana ekran açılsın?' $c }
  if (-not $pick) { return }
  Invoke-PkgBatch @($pick) 'enable'
  Info-Box "Eski ana ekran açıldı: $pick`nHome tuşuna basınca Android hangisini kullanacağını sorabilir."
}

# Topluluk deposundan (Gathin23/cleanyourtv) bu TV'ye benzeyen kapatma listeleri
function Find-RepoLists {
  $mf = (Sh 'getprop ro.product.manufacturer').ToLower(); $mo = (Sh 'getprop ro.product.model').ToLower(); $dv = (Sh 'getprop ro.product.device').ToLower()
  $hdr = @{ 'User-Agent' = 'TvPanel' }
  $tree = Invoke-RestMethod 'https://api.github.com/repos/Gathin23/cleanyourtv/git/trees/HEAD?recursive=1' -Headers $hdr -TimeoutSec 25
  $dirs = @($tree.tree | ForEach-Object { if ($_.path -match '^examples/([^/]+)/debloat\.txt$') { $Matches[1] } })
  $brand = ($mf -split '[^a-z0-9]+' | Where-Object { $_ })[0]
  $tok = @(($mf + ' ' + $mo + ' ' + $dv) -split '[^a-z0-9]+' | Where-Object { $_.Length -ge 2 -and @('tv', 'android', 'smart', 'the', 'co', 'ltd', 'inc') -notcontains $_ } | Select-Object -Unique)
  $cand = @($dirs | ForEach-Object {
      $parts = $_ -split '-'; $s = @($parts | Where-Object { $tok -contains $_ }).Count
      [pscustomobject]@{ Dir = $_; Score = $s; Brand = [bool]($brand -and $_.StartsWith($brand)); Desc = '' }
    } | Where-Object { $_.Brand -or $_.Score -gt 0 } | Sort-Object @{ e = 'Brand'; d = $true }, @{ e = 'Score'; d = $true } | Select-Object -First 30)
  foreach ($c in $cand) {
    try {
      $j = (Invoke-WebRequest "https://raw.githubusercontent.com/Gathin23/cleanyourtv/HEAD/examples/$($c.Dir)/tv.json" -UseBasicParsing -TimeoutSec 6 -Headers $hdr).Content | ConvertFrom-Json
      $c.Desc = [string]$j.tv; $txt = ("$($j.tv) $($j.notes)").ToLower()
      if ($dv -and $txt.Contains($dv)) { $c.Score += 5 }; if ($mo -and $txt.Contains($mo)) { $c.Score += 3 }
    } catch {}
  }
  return @($cand | Sort-Object Score -Descending | Select-Object -First 10)
}
function Get-RepoPackages([string]$dir) {
  $raw = (Invoke-WebRequest "https://raw.githubusercontent.com/Gathin23/cleanyourtv/HEAD/examples/$dir/debloat.txt" -UseBasicParsing -TimeoutSec 15 -Headers @{ 'User-Agent' = 'TvPanel' }).Content
  return @($raw -split "`n" | ForEach-Object { ($_ -replace '#.*$', '').Trim() } | Where-Object { $_ -match '^[A-Za-z0-9_.]+$' } | Select-Object -Unique)
}
function Save-Screenshot {
  [void](Sh 'screencap -p /sdcard/tvp.png')
  $f = Join-Path $Data ('screen-{0:yyyyMMdd-HHmmss}.png' -f (Get-Date))
  [void](Invoke-Adb @('pull', '/sdcard/tvp.png', $f)); [void](Sh 'rm /sdcard/tvp.png')
  if (Test-Path $f) { Write-Log "Ekran görüntüsü: $f"; Start-Process $f } else { Info-Box 'Ekran görüntüsü alınamadı.' }
}

# ---------- Kendini sınama (salt okunur): TVP_SELFTEST=<tv ip> ----------
if ($env:TVP_SELFTEST) {
  if (-not (Initialize-Adb)) { 'ADB YOK'; return }
  $f = Find-Tvs; 'Bulunan: ' + (($f | ForEach-Object { "$($_.Name)@$($_.Ip) adb=$($_.Adb)" }) -join ' | ')
  $ip = $env:TVP_SELFTEST; if (Connect-Tv $ip -Silent) { 'Bağlandı: ' + $script:Dev; Get-Info; Get-Packages; 'Paket nesnesi: ' + $script:Pkgs.Count; 'Ana ekran adaylari: ' + ((Get-HomePkgs) -join ', '); 'Mevcut ana ekran: ' + (Get-CurrentHome); 'Kapatilabilir ana ekran: ' + ((Get-StockHome) -join ', '); 'Depo adaylari: '; Find-RepoLists | Select-Object -First 4 | ForEach-Object { '  {0} | puan {1} | {2}' -f $_.Dir, $_.Score, $_.Desc } } else { 'Bağlanamadı' }
  return
}

# ---------- Arayüz ----------
function New-Ctl($type, $parent, $x, $y, $w, $h, $text) {
  $c = New-Object "System.Windows.Forms.$type"
  $c.Location = New-Object Drawing.Point($x, $y); $c.Size = New-Object Drawing.Size($w, $h)
  if ($text) { $c.Text = $text }
  $parent.Controls.Add($c); return $c
}
function Set-Status($t) { $lblStatus.Text = $t }

$form = New-Object Windows.Forms.Form
$form.Text = 'TvPanel - Android TV Yönetimi'; $form.Size = New-Object Drawing.Size(980, 740); $form.StartPosition = 'CenterScreen'
$form.Font = New-Object Drawing.Font('Segoe UI', 9)

$btnScan = New-Ctl Button $form 10 10 90 28 'Ağı tara'
$cmbDev = New-Ctl ComboBox $form 110 12 380 24 ''; $cmbDev.DropDownStyle = 'DropDownList'
[void](New-Ctl Label $form 500 16 25 20 'IP:')
$txtIp = New-Ctl TextBox $form 525 12 120 24 ''
$btnConn = New-Ctl Button $form 655 10 100 28 'Bağlan'
$lblStatus = New-Ctl Label $form 10 46 600 20 'Bağlı değil.'
[void](New-Ctl Label $form 620 46 100 20 'Ek ağ aralığı:')
$txtExtra = New-Ctl TextBox $form 722 43 233 24 ''

$tabs = New-Ctl TabControl $form 10 75 945 440 ''; $tabs.Anchor = 'Top,Left,Right,Bottom'
$tabInfo, $tabPkg, $tabPre, $tabHome, $tabTools = 'Bilgi', 'Paketler', 'Hazır ayarlar', 'Ana ekran ve uygulamalar', 'Araçlar ve kumanda' | ForEach-Object { $t = New-Object Windows.Forms.TabPage $_; $tabs.TabPages.Add($t); $t }

$script:LogBox = New-Ctl TextBox $form 10 525 945 165 ''
$script:LogBox.Multiline = $true; $script:LogBox.ReadOnly = $true; $script:LogBox.ScrollBars = 'Vertical'; $script:LogBox.Anchor = 'Left,Right,Bottom'

# Bilgi
$txtInfo = New-Ctl TextBox $tabInfo 10 45 915 355 ''; $txtInfo.Multiline = $true; $txtInfo.ReadOnly = $true; $txtInfo.Font = New-Object Drawing.Font('Consolas', 10); $txtInfo.Anchor = 'Top,Left,Right,Bottom'
$btnInfo = New-Ctl Button $tabInfo 10 10 120 28 'Bilgiyi yenile'

# Paketler
$txtSearch = New-Ctl TextBox $tabPkg 10 10 220 24 ''
$cmbFilter = New-Ctl ComboBox $tabPkg 240 10 170 24 ''; $cmbFilter.DropDownStyle = 'DropDownList'; [void]$cmbFilter.Items.AddRange(@('Tümü', 'Yalnızca kapalı', 'Sonradan yüklenen')); $cmbFilter.SelectedIndex = 0
$btnLoad = New-Ctl Button $tabPkg 420 8 90 28 'Yenile'
$btnOff = New-Ctl Button $tabPkg 520 8 130 28 'İşaretlileri kapat'
$btnOn = New-Ctl Button $tabPkg 660 8 130 28 'İşaretlileri aç'
$btnDel = New-Ctl Button $tabPkg 800 8 125 28 'Yüklenenleri kaldır'
$lv = New-Ctl ListView $tabPkg 10 45 915 355 ''
$lv.View = 'Details'; $lv.CheckBoxes = $true; $lv.FullRowSelect = $true; $lv.GridLines = $true; $lv.Anchor = 'Top,Left,Right,Bottom'
[void]$lv.Columns.Add('Paket', 560); [void]$lv.Columns.Add('Durum', 90); [void]$lv.Columns.Add('Tür', 150)

# Hazır ayarlar
$lstPre = New-Ctl ListBox $tabPre 10 10 400 80 ''; foreach ($k in $Presets.Keys) { [void]$lstPre.Items.Add($k) }; $lstPre.SelectedIndex = 0
$txtPre = New-Ctl TextBox $tabPre 10 100 915 270 ''; $txtPre.Multiline = $true; $txtPre.ReadOnly = $true; $txtPre.ScrollBars = 'Vertical'; $txtPre.Anchor = 'Top,Left,Right,Bottom'
$btnPre = New-Ctl Button $tabPre 430 10 200 32 'Seçili ayarı uygula'
$btnUndo = New-Ctl Button $tabPre 430 52 200 32 'Son işlemi geri al'
$btnFind = New-Ctl Button $tabPre 640 10 285 32 "Bu TV'ye uygun listeyi bul (GitHub)"

# Ana ekran ve uygulamalar
$btnHomeStock = New-Ctl Button $tabHome 10 10 330 32 'Eski ana ekranı geri getir'
$btnHomeLtv = New-Ctl Button $tabHome 10 52 330 32 "LtvLauncher'ı varsayılan ana ekran yap"
$btnLtvInst = New-Ctl Button $tabHome 10 94 330 32 "LtvLauncher'ı indir ve kur (GitHub)"
$btnApk = New-Ctl Button $tabHome 10 136 330 32 'APK dosyası seç ve TV''ye kur'
$btnHomeNow = New-Ctl Button $tabHome 10 178 330 32 'Mevcut ana ekranı göster'

# Araçlar ve kumanda (Android keycode numaraları)
$KeyBg = [Drawing.Color]::FromArgb(70, 70, 78)
function New-Key($parent, $text, $code, $x, $y, $w, $h, $bg) {
  $b = New-Object Windows.Forms.Button; $b.Text = $text; $b.Tag = $code
  $b.Location = New-Object Drawing.Point($x, $y); $b.Size = New-Object Drawing.Size($w, $h)
  $b.FlatStyle = 'Flat'; $b.FlatAppearance.BorderSize = 0
  $b.BackColor = if ($bg) { $bg } else { $KeyBg }
  $b.ForeColor = if ($b.BackColor.GetBrightness() -gt 0.55) { [Drawing.Color]::Black } else { [Drawing.Color]::White }
  $b.Add_Click({ param($s, $e); try { if (Test-Conn) { [void](Sh "input keyevent $($s.Tag)") } } catch { Write-Log "Hata: $_" } })
  $parent.Controls.Add($b)
}
$cRed = [Drawing.Color]::FromArgb(200, 60, 60); $cGreen = [Drawing.Color]::FromArgb(60, 170, 80)
$cYellow = [Drawing.Color]::FromArgb(240, 210, 60); $cBlue = [Drawing.Color]::FromArgb(60, 110, 200)

# 1) Kumanda gövdesi
$pnlRemote = New-Ctl Panel $tabTools 10 8 270 395 ''; $pnlRemote.BackColor = [Drawing.Color]::FromArgb(36, 36, 40)
$gp = New-Object Drawing.Drawing2D.GraphicsPath; $r = 36; $pw = $pnlRemote.Width; $ph = $pnlRemote.Height
$gp.AddArc(0, 0, $r, $r, 180, 90); $gp.AddArc($pw - $r, 0, $r, $r, 270, 90); $gp.AddArc($pw - $r, $ph - $r, $r, $r, 0, 90); $gp.AddArc(0, $ph - $r, $r, $r, 90, 90); $gp.CloseFigure()
$pnlRemote.Region = New-Object Drawing.Region($gp)
New-Key $pnlRemote 'Güç' 26 14 14 72 32 $cRed; New-Key $pnlRemote 'Uyku' 223 99 14 72 32; New-Key $pnlRemote 'Uyandır' 224 184 14 72 32
New-Key $pnlRemote 'Giriş' 178 14 54 72 30; New-Key $pnlRemote 'TV' 170 99 54 72 30; New-Key $pnlRemote 'Rehber' 172 184 54 72 30
New-Key $pnlRemote 'Ayarlar' 176 14 90 72 30; New-Key $pnlRemote 'Bilgi' 165 99 90 72 30; New-Key $pnlRemote 'Altyazı' 175 184 90 72 30
New-Key $pnlRemote 'Yukarı' 19 105 134 60 40; New-Key $pnlRemote 'Sol' 21 40 178 60 40; New-Key $pnlRemote 'OK' 23 105 178 60 40 $cBlue
New-Key $pnlRemote 'Sağ' 22 170 178 60 40; New-Key $pnlRemote 'Aşağı' 20 105 222 60 40
New-Key $pnlRemote 'Geri' 4 14 274 72 34; New-Key $pnlRemote 'Home' 3 99 274 72 34; New-Key $pnlRemote 'Menü' 82 184 274 72 34
New-Key $pnlRemote 'Ses +' 24 14 318 72 30; New-Key $pnlRemote 'Ses -' 25 14 352 72 30
New-Key $pnlRemote 'Sessiz' 164 99 318 72 64
New-Key $pnlRemote 'Kanal +' 166 184 318 72 30; New-Key $pnlRemote 'Kanal -' 167 184 352 72 30

# 2) Rakamlar, renkli tuşlar, medya
$grpNum = New-Ctl GroupBox $tabTools 295 6 300 190 'Rakamlar'
$num = 8, 9, 10, 11, 12, 13, 14, 15, 16
for ($i = 0; $i -lt 9; $i++) { New-Key $grpNum "$($i + 1)" $num[$i] (12 + ($i % 3) * 96) (20 + [math]::Floor($i / 3) * 40) 90 36 }
New-Key $grpNum '0' 7 108 140 90 36
$grpCol = New-Ctl GroupBox $tabTools 295 200 300 56 'Renkli tuşlar'
New-Key $grpCol 'Kırmızı' 183 12 20 66 28 $cRed; New-Key $grpCol 'Yeşil' 184 84 20 66 28 $cGreen; New-Key $grpCol 'Sarı' 185 156 20 66 28 $cYellow; New-Key $grpCol 'Mavi' 186 228 20 60 28 $cBlue
$grpMed = New-Ctl GroupBox $tabTools 295 262 300 112 'Medya'
$med = @(@('Önceki', 88), @('Geri sar', 89), @('Oyn/Dur', 85), @('İleri sar', 90), @('Sonraki', 87), @('Durdur', 86), @('Oynat', 126), @('Duraklat', 127))
for ($i = 0; $i -lt 8; $i++) { New-Key $grpMed $med[$i][0] $med[$i][1] (10 + ($i % 4) * 72) (20 + [math]::Floor($i / 4) * 40) 68 34 }

# 3) Diğer tuşlar, metin, araçlar
$grpOth = New-Ctl GroupBox $tabTools 605 6 325 140 'Diğer tuşlar'
$oth = @(@('Arama', 84), @('Asistan', 219), @('Sesli arama', 231), @('Son uyg.', 187), @('Üst menü', 226), @('Enter', 66), @('Sayfa +', 92), @('Sayfa -', 93), @('Sil', 67))
for ($i = 0; $i -lt 9; $i++) { New-Key $grpOth $oth[$i][0] $oth[$i][1] (10 + ($i % 3) * 104) (20 + [math]::Floor($i / 3) * 38) 98 32 }
$grpTxt = New-Ctl GroupBox $tabTools 605 150 325 64 'Metin gönder'
$txtSend = New-Ctl TextBox $grpTxt 10 24 210 24 ''
$btnSend = New-Ctl Button $grpTxt 226 22 88 28 'Gönder'
$grpTool = New-Ctl GroupBox $tabTools 605 218 325 180 'Araçlar'
$btnShot = New-Ctl Button $grpTool 10 22 305 34 'Ekran görüntüsü al'
$btnReboot = New-Ctl Button $grpTool 10 60 305 34 "TV'yi yeniden başlat"
$btnAdbOff = New-Ctl Button $grpTool 10 98 305 34 "TV'de ADB'yi kapat"
$btnFolder = New-Ctl Button $grpTool 10 136 305 34 'Veri klasörünü aç (yedek, günlük)'

# --- Olaylar ---
function Fill-Pkgs {
  $script:Filling = $true; $lv.BeginUpdate(); $lv.Items.Clear()
  $q = $txtSearch.Text.Trim().ToLower(); $f = $cmbFilter.SelectedIndex
  foreach ($p in $script:Pkgs) {
    if ($q -and -not $p.Pkg.ToLower().Contains($q)) { continue }
    if ($f -eq 1 -and -not $p.Disabled) { continue }
    if ($f -eq 2 -and -not $p.User) { continue }
    $i = New-Object Windows.Forms.ListViewItem -ArgumentList $p.Pkg
    [void]$i.SubItems.Add($(if ($p.Disabled) { 'Kapalı' } else { 'Açık' })); [void]$i.SubItems.Add($(if ($p.User) { 'Sonradan yüklenen' } else { 'Sistem' }))
    $i.Checked = $script:Checked.Contains($p.Pkg); if ($p.Disabled) { $i.ForeColor = [Drawing.Color]::Gray }
    [void]$lv.Items.Add($i)
  }
  $lv.EndUpdate(); $script:Filling = $false
}
function Refresh-Pkgs { $form.Cursor = 'WaitCursor'; Get-Packages; Fill-Pkgs; $form.Cursor = 'Default'; Set-Status "Bağlı: $($script:Dev)  |  $($script:Pkgs.Count) paket" }
function Get-Selected { @($script:Checked | Where-Object { $_ }) }

$lv.Add_ItemChecked({ param($s, $e); if ($script:Filling) { return }; if ($e.Item.Checked) { [void]$script:Checked.Add($e.Item.Text) } else { [void]$script:Checked.Remove($e.Item.Text) } })
$txtSearch.Add_TextChanged({ Fill-Pkgs }); $cmbFilter.Add_SelectedIndexChanged({ Fill-Pkgs })
$cmbDev.Add_SelectedIndexChanged({ if ($cmbDev.SelectedIndex -ge 0 -and $script:Found.Count -gt $cmbDev.SelectedIndex) { $txtIp.Text = $script:Found[$cmbDev.SelectedIndex].Ip } })

function Start-Scan {
  Set-Status 'Ağ taranıyor...'; $form.Cursor = 'WaitCursor'
  $script:Found = @(Find-Tvs ($txtExtra.Text -split '[,;\s]+')); $cmbDev.Items.Clear()
  foreach ($d in $script:Found) { [void]$cmbDev.Items.Add(('{0}  -  {1}  [ADB {2}]' -f $d.Name, $d.Ip, $(if ($d.Adb) { 'açık' } else { 'kapalı' }))) }
  $form.Cursor = 'Default'
  if ($script:Found.Count) { $cmbDev.SelectedIndex = 0 }
  Set-Status "$($script:Found.Count) cihaz bulundu."; Write-Log "Tarama: $($script:Found.Count) cihaz."
}
$btnScan.Add_Click({ try { Start-Scan } catch { Write-Log "Hata: $_" } })
$btnConn.Add_Click({
  try {
    if (-not $script:Adb -and -not (Initialize-Adb)) { return }
    $form.Cursor = 'WaitCursor'
    if (Connect-Tv $txtIp.Text.Trim()) { Set-Status "Bağlı: $($script:Dev)"; $txtInfo.Text = Get-Info; Refresh-Pkgs }
    $form.Cursor = 'Default'
  } catch { $form.Cursor = 'Default'; Write-Log "Hata: $_" }
})
$btnInfo.Add_Click({ try { if (Test-Conn) { $txtInfo.Text = Get-Info } } catch { Write-Log "Hata: $_" } })
$btnLoad.Add_Click({ try { if (Test-Conn) { Refresh-Pkgs } } catch { Write-Log "Hata: $_" } })
$btnOff.Add_Click({ try {
  if (-not (Test-Conn)) { return }; $s = Get-Selected
  if (-not $s) { Info-Box 'Hiç paket işaretlenmedi.'; return }
  if (Confirm-Box "$($s.Count) paket KAPATILACAK (silinmez, sonra açılabilir). Devam?") { Invoke-PkgBatch $s 'disable'; Refresh-Pkgs }
} catch { Write-Log "Hata: $_" } })
$btnOn.Add_Click({ try {
  if (-not (Test-Conn)) { return }; $s = Get-Selected
  if (-not $s) { Info-Box 'Hiç paket işaretlenmedi.'; return }
  if (Confirm-Box "$($s.Count) paket AÇILACAK. Devam?") { Invoke-PkgBatch $s 'enable'; Refresh-Pkgs }
} catch { Write-Log "Hata: $_" } })
$btnDel.Add_Click({ try {
  if (-not (Test-Conn)) { return }
  $userPk = @($script:Pkgs | Where-Object { $_.User } | ForEach-Object { $_.Pkg }); $s = @(Get-Selected | Where-Object { $userPk -contains $_ })
  if (-not $s) { Info-Box 'İşaretli, sonradan yüklenmiş uygulama yok. (Sistem paketleri silinmez, yalnızca kapatılır.)'; return }
  if (Confirm-Box "$($s.Count) uygulama KALDIRILACAK ve GERİ ALINAMAZ:`n$($s -join "`n")`nDevam?") { Invoke-PkgBatch $s 'uninstall'; $s | ForEach-Object { [void]$script:Checked.Remove($_) }; Refresh-Pkgs }
} catch { Write-Log "Hata: $_" } })

$lstPre.Add_SelectedIndexChanged({ $k = $lstPre.SelectedItem; if ($k) { $txtPre.Text = (@("Bu ayar şu paketleri KAPATIR (silmez):", "") + $Presets[$k]) -join "`r`n" } })
$txtPre.Text = (@("Bu ayar şu paketleri KAPATIR (silmez):", "") + $Presets[$lstPre.SelectedItem]) -join "`r`n"
$btnPre.Add_Click({ try {
  if (-not (Test-Conn)) { return }
  $inst = @((Sh 'pm list packages') -split "`n" | ForEach-Object { ($_ -replace '^package:', '').Trim() })
  $homes = @(Get-HomePkgs)
  $todo = @($Presets[$lstPre.SelectedItem] | Where-Object { ($inst -contains $_) -and ($homes -notcontains $_) })
  if (-not $todo) { Info-Box 'Bu TV''de uygulanacak paket kalmadı.'; return }
  if (Confirm-Box "$($todo.Count) paket kapatılacak (önce yedek alınır, geri alınabilir). Devam?") { Invoke-PkgBatch $todo 'disable'; Refresh-Pkgs }
} catch { Write-Log "Hata: $_" } })
$btnUndo.Add_Click({ try { if (Test-Conn) { Undo-LastBatch; Refresh-Pkgs } } catch { Write-Log "Hata: $_" } })

$btnFind.Add_Click({ try {
  if (-not (Test-Conn)) { return }
  $form.Cursor = 'WaitCursor'; Set-Status 'Depoda bu TV''ye benzeyen listeler aranıyor...'
  $c = @(Find-RepoLists); $form.Cursor = 'Default'; Set-Status "Bağlı: $($script:Dev)"
  if (-not $c) { Info-Box 'Depoda bu TV''ye benzeyen bir liste bulunamadı.'; return }
  $pick = Select-Item 'Bu TV''ye en yakın listeler (puan yüksek = daha yakın)' @($c | ForEach-Object { '{0}  |  puan {1}  |  {2}' -f $_.Dir, $_.Score, $_.Desc })
  if (-not $pick) { return }
  $dir = ($pick -split '  \|  ')[0]
  $pk = @(Get-RepoPackages $dir)
  if (-not $pk) { Info-Box 'Listede paket bulunamadı.'; return }
  $name = "Depo: $dir ($($pk.Count) paket)"; $Presets[$name] = $pk; [void]$lstPre.Items.Add($name); $lstPre.SelectedItem = $name
  Info-Box "Liste topluluk deposundan geldi (github.com/Gathin23/cleanyourtv). Sağdaki listeyi okuyun; uygulamak için 'Seçili ayarı uygula'ya basın. Yalnızca bu TV'de kurulu paketler kapatılır, ana ekran paketleri atlanır ve geri alınabilir."
} catch { $form.Cursor = 'Default'; Write-Log "Hata: $_" } })
$btnHomeStock.Add_Click({ try { if (Test-Conn) { Restore-StockHome } } catch { Write-Log "Hata: $_" } })
$btnHomeLtv.Add_Click({ try { if (Test-Conn) { Set-LtvHome } } catch { Write-Log "Hata: $_" } })
$btnLtvInst.Add_Click({ try { if (Test-Conn) { Install-Ltv } } catch { Write-Log "Hata: $_" } })
$btnApk.Add_Click({ try {
  if (-not (Test-Conn)) { return }
  $dlg = New-Object Windows.Forms.OpenFileDialog; $dlg.Filter = 'Android paketi (*.apk)|*.apk'
  if ($dlg.ShowDialog() -eq 'OK' -and (Confirm-Box "Kurulsun mu?`n$($dlg.FileName)")) { Install-Apk $dlg.FileName }
} catch { Write-Log "Hata: $_" } })
$btnHomeNow.Add_Click({ try { if (Test-Conn) { Info-Box ((Get-Info) -split "`r`n" | Where-Object { $_ -like 'Ana ekran*' }) } } catch { Write-Log "Hata: $_" } })

$btnSend.Add_Click({ try {
  if (-not (Test-Conn)) { return }; $x = $txtSend.Text
  if ($x -notmatch '^[\x20-\x7E]+$' -or $x.Contains("'")) { Info-Box 'Yalnızca ASCII karakterler gönderilebilir (Türkçe harf ve tek tırnak yok).'; return }
  [void](Sh "input text '$($x -replace ' ', '%s')'")
} catch { Write-Log "Hata: $_" } })
$btnShot.Add_Click({ try { if (Test-Conn) { Save-Screenshot } } catch { Write-Log "Hata: $_" } })
$btnReboot.Add_Click({ try { if ((Test-Conn) -and (Confirm-Box "TV yeniden başlatılsın mı?")) { [void](Invoke-Adb @('reboot')); $script:Dev = $null; Set-Status 'TV yeniden başlıyor, bir dakika sonra tekrar bağlanın.' } } catch { Write-Log "Hata: $_" } })
$btnAdbOff.Add_Click({ try { if ((Test-Conn) -and (Confirm-Box "TV'de ADB kapatılacak. Tekrar açmak için kumandadan Geliştirici seçeneklerine girmeniz gerekir. Devam?")) { [void](Sh 'settings put global adb_enabled 0'); Write-Log 'ADB kapatıldı.'; $script:Dev = $null; Set-Status 'ADB kapatıldı, bağlantı kesildi.' } } catch { Write-Log "Hata: $_" } })
$btnFolder.Add_Click({ Start-Process explorer.exe $Data })

$form.Add_Shown({
  try {
    if (-not (Initialize-Adb)) { Set-Status 'ADB yok. Bağlan düğmesiyle tekrar deneyin.'; return }
    Write-Log "ADB: $($script:Adb)"
    if ((Test-Path $LastTv) -and (Connect-Tv ((Get-Content $LastTv -Raw).Trim()) -Silent)) {
      $txtIp.Text = (Get-Content $LastTv -Raw).Trim(); Set-Status "Bağlı: $($script:Dev)"; $txtInfo.Text = Get-Info; Refresh-Pkgs
    } else { Start-Scan }
  } catch { Write-Log "Hata: $_" }
})
if ($env:TVP_TAB) { $tabs.SelectedIndex = [int]$env:TVP_TAB }
[void]$form.ShowDialog()
