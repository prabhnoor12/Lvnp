param(
    [int]$Port = 8080,
    [string]$Database = "server-data/learn-vlc-server.db",
    [string]$BootstrapToken = $env:LEARN_VLC_BOOTSTRAP_TOKEN
)

if ([string]::IsNullOrWhiteSpace($BootstrapToken)) {
    throw "Pass -BootstrapToken or set LEARN_VLC_BOOTSTRAP_TOKEN before starting the server."
}

$env:LEARN_VLC_SERVER_PORT = $Port
$env:LEARN_VLC_SERVER_DB = $Database
$env:LEARN_VLC_BOOTSTRAP_TOKEN = $BootstrapToken

$jackson = (Get-ChildItem ".m2/repository/com/fasterxml/jackson/core/jackson-databind/2.18.3/*.jar").FullName
$jacksonCore = (Get-ChildItem ".m2/repository/com/fasterxml/jackson/core/jackson-core/2.18.3/*.jar").FullName
$jacksonAnnotations = (Get-ChildItem ".m2/repository/com/fasterxml/jackson/core/jackson-annotations/2.18.3/*.jar").FullName
$sqlite = (Get-ChildItem ".m2/repository/org/xerial/sqlite-jdbc/3.53.1.0/*.jar").FullName
$classpath = "target/classes;$jackson;$jacksonCore;$jacksonAnnotations;$sqlite"

& mvn -s maven-settings.xml "-Dmaven.compiler.fork=true" -DskipTests compile
if ($LASTEXITCODE -ne 0) { throw "Compilation failed." }
& java --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow -cp $classpath com.learnvlc.server.HostedServer
