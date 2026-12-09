param([string]$JdkHome = $env:JAVA_HOME)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if ($JdkHome) {
    $compiler = Join-Path $JdkHome 'bin/javac.exe'
    $java = Join-Path $JdkHome 'bin/java.exe'
    $jar = Join-Path $JdkHome 'bin/jar.exe'
} else {
    $compiler = (Get-Command javac -ErrorAction Stop).Source
    $java = (Get-Command java -ErrorAction Stop).Source
    $jar = (Get-Command jar -ErrorAction Stop).Source
}

$classes = 'target/classes'
$testClasses = 'target/test-classes'
New-Item -ItemType Directory -Force $classes, $testClasses, 'lib' | Out-Null
$dependencies = @(
    @{ Path = 'org/apache/activemq/activemq-all/6.1.6'; File = 'activemq-all-6.1.6.jar' },
    @{ Path = 'jakarta/annotation/jakarta.annotation-api/2.1.1'; File = 'jakarta.annotation-api-2.1.1.jar' },
    @{ Path = 'org/apache/logging/log4j/log4j-api/2.24.3'; File = 'log4j-api-2.24.3.jar' },
    @{ Path = 'org/apache/logging/log4j/log4j-core/2.24.3'; File = 'log4j-core-2.24.3.jar' },
    @{ Path = 'org/apache/logging/log4j/log4j-slf4j2-impl/2.24.3'; File = 'log4j-slf4j2-impl-2.24.3.jar' }
)
foreach ($dependency in $dependencies) {
    $destination = Join-Path 'lib' $dependency.File
    if (-not (Test-Path -LiteralPath $destination)) {
        $previous = Join-Path '../mom/lib' $dependency.File
        if (Test-Path -LiteralPath $previous) {
            Copy-Item -LiteralPath $previous -Destination $destination
        } else {
            Invoke-WebRequest -Uri "https://repo.maven.apache.org/maven2/$($dependency.Path)/$($dependency.File)" -OutFile $destination
        }
    }
}

$sources = @(Get-ChildItem src/main/java -Recurse -Filter '*.java' | ForEach-Object FullName)
& $compiler -encoding UTF-8 --release 25 -cp 'lib/*' -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha na compilação.' }
Copy-Item src/main/resources/* $classes -Force
$tests = @(Get-ChildItem src/test/java -Recurse -Filter '*.java' | ForEach-Object FullName)
& $compiler -encoding UTF-8 --release 25 -cp "$classes;lib/*" -d $testClasses $tests
if ($LASTEXITCODE -ne 0) { throw 'Falha na compilação dos testes.' }
& $java -cp "$classes;$testClasses;lib/*" br.com.victorsfec.projetofinal.AppTest
if ($LASTEXITCODE -ne 0) { throw 'Falha nos testes.' }

$entrypoints = [ordered]@{
    chat = 'chat.ChatApp'
    espiao = 'espiao.EspiaoApp'
    mom = 'mom.MomGateway'
    mediador = 'mediador.MediadorApp'
}
$classpath = ($dependencies | ForEach-Object { "../lib/$($_.File)" }) -join ' '
foreach ($kind in $entrypoints.Keys) {
    $manifest = @('Manifest-Version: 1.0', "Main-Class: br.com.victorsfec.projetofinal.$($entrypoints[$kind])",
        "Class-Path: $classpath", '', '') -join [Environment]::NewLine
    [System.IO.File]::WriteAllText((Join-Path $PSScriptRoot 'target/MANIFEST.MF'), $manifest, [Text.UTF8Encoding]::new($false))
    & $jar --create --file "target/projeto-final-1.0-$kind.jar" --manifest target/MANIFEST.MF -C $classes .
    if ($LASTEXITCODE -ne 0) { throw "Falha ao gerar o JAR $kind." }
}
Write-Host 'Compilação, testes e quatro JARs concluídos.'
