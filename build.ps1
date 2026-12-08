param([switch]$SkipTests)
$ErrorActionPreference='Stop'
$projectRoot=$PSScriptRoot
$javac=(Get-Command javac -ErrorAction Stop).Source
$javaBin=Split-Path $javac
$jarTool=Join-Path $javaBin 'jar.exe'
if(-not(Test-Path $jarTool)){
 $settings=& java '-XshowSettings:properties' '-version' 2>&1 | Out-String
 $detectedJdk=[regex]::Match($settings,'(?m)^\s*java.home = (.+)$').Groups[1].Value.Trim()
 if($detectedJdk){$javaBin=Join-Path $detectedJdk 'bin';$jarTool=Join-Path $javaBin 'jar.exe';$javac=Join-Path $javaBin 'javac.exe'}
 if(-not(Test-Path $jarTool)){throw '未找到 JDK jar 工具，请配置 JDK 的 bin 路径。'}
}
$runtimeVersion=& $javac -version 2>&1
if("$runtimeVersion" -notmatch 'javac (\d+)' -or [int]$Matches[1] -lt 25){throw '构建需要 JDK 25 或更新版本（BetterModel 3.7.1 API 的要求）。'}
$descriptor=Get-Content (Join-Path $projectRoot 'src/main/resources/plugin.yml') -Raw
$pluginVersion=[regex]::Match($descriptor,'(?m)^version:\s*[''"\s]*([^''"\s]+)').Groups[1].Value
if(-not $pluginVersion){throw 'plugin.yml 缺少版本号'}
$compileLibraries=Join-Path $projectRoot 'lib/*'
foreach($required in @('CraftEngine.jar','BetterModel-3.7.1.jar','paper-api-1.21.11-R0.1-SNAPSHOT.jar')){if(-not(Test-Path (Join-Path $projectRoot "lib/$required"))){throw "缺少编译 API：lib/$required；请阅读 lib/README.md。"}}
$classes=Join-Path $projectRoot 'target/classes'
New-Item -ItemType Directory -Force $classes | Out-Null
$sources=Get-ChildItem (Join-Path $projectRoot 'src/main/java') -Recurse -Filter '*.java' | ForEach-Object FullName
& $javac -encoding UTF-8 --release 21 -cp $compileLibraries -d $classes $sources
if($LASTEXITCODE -ne 0){throw 'Java 编译失败'}
Copy-Item (Join-Path $projectRoot 'src/main/resources/*') $classes -Recurse -Force
if(-not $SkipTests){
 $testClasses=Join-Path $projectRoot 'target/test-classes'
 New-Item -ItemType Directory -Force $testClasses | Out-Null
 & $javac -encoding UTF-8 --release 21 -cp "$compileLibraries;$classes" -d $testClasses (Join-Path $projectRoot 'src/test/java/com/cloudxmc/cloudaircraft/RegressionChecks.java')
 if($LASTEXITCODE -ne 0){throw '回归检查编译失败'}
 & (Join-Path $javaBin 'java.exe') -cp "$compileLibraries;$classes;$testClasses" com.cloudxmc.cloudaircraft.RegressionChecks
 if($LASTEXITCODE -ne 0){throw '回归检查失败'}
}
$artifact=Join-Path $projectRoot "target/CloudAircraft-$pluginVersion.jar"
& $jarTool --create --file $artifact -C $classes .
if($LASTEXITCODE -ne 0){throw '打包失败'}
Write-Output $artifact
Write-Output (Get-FileHash $artifact -Algorithm SHA256).Hash
