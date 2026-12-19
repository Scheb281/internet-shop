$ErrorActionPreference = 'Stop'

function Test-DockerLinux {
    $ErrorActionPreference = 'Continue'
    $engine = & docker.exe info --format '{{.OSType}}' 2>$null
    return ($LASTEXITCODE -eq 0 -and $engine -eq 'linux')
}

function New-ShopCredential($name) {
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $bytes = New-Object byte[] 24
        $random.GetBytes($bytes)
        $password = 'Aa1!' + [BitConverter]::ToString($bytes).Replace('-', '')
        $secure = [Security.SecureString]::new()
        foreach ($character in $password.ToCharArray()) { $secure.AppendChar($character) }
        $secure.MakeReadOnly()
        return [PSCredential]::new($name, $secure)
    } finally {
        $random.Dispose()
    }
}

function Wait-ShopSql($container) {
    $ErrorActionPreference = 'Continue'
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        & docker.exe exec --env SQLCMDPASSWORD $container /opt/mssql-tools18/bin/sqlcmd -S localhost -U sa -C -b -l 2 -Q 'SET NOCOUNT ON; SELECT 1;' 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { return }
        Start-Sleep -Seconds 2
    }
    throw "SQL Server is not ready. Check: docker logs $container"
}

function Set-LocalShopDatabase {
    if (-not (Get-Command docker.exe -ErrorAction SilentlyContinue)) {
        throw 'Install Docker Desktop and make docker.exe available on PATH.'
    }
    if (-not (Test-DockerLinux)) {
        Write-Host 'Starting Docker Desktop...'
        & docker.exe desktop start --detach
        if ($LASTEXITCODE -ne 0) { throw 'Open Docker Desktop and select Linux containers.' }
        for ($attempt = 0; $attempt -lt 45; $attempt++) {
            if (Test-DockerLinux) { break }
            Start-Sleep -Seconds 2
        }
        if (-not (Test-DockerLinux)) { throw 'Docker Desktop did not start in Linux container mode.' }
    }

    $sqlPort = 14330
    if ($env:SHOP_LOCAL_SQL_PORT -and
        (-not [int]::TryParse($env:SHOP_LOCAL_SQL_PORT, [ref]$sqlPort) -or $sqlPort -lt 1 -or $sqlPort -gt 65535)) {
        throw 'SHOP_LOCAL_SQL_PORT must be a TCP port from 1 to 65535.'
    }
    $container = "internet-shop-local-sql-$sqlPort"
    $volume = "$container-data"
    $stateRoot = $env:SHOP_LOCAL_STATE_DIR
    if (-not $stateRoot) { $stateRoot = Join-Path $env:LOCALAPPDATA 'InternetShop' }
    $state = Join-Path $stateRoot "$sqlPort"
    New-Item -ItemType Directory -Force -Path $state | Out-Null
    $credentialsPath = Join-Path $state 'credentials.xml'
    $lock = [IO.File]::Open((Join-Path $state 'setup.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
    try {
        $existing = & docker.exe ps -a --filter "name=^/$container$" --format '{{.Names}}'
        if ($LASTEXITCODE -ne 0) { throw 'Unable to list Docker containers.' }
        if (Test-Path -LiteralPath $credentialsPath) {
            $credentials = Import-Clixml -LiteralPath $credentialsPath
        } else {
            $savedVolume = & docker.exe volume ls --filter "name=^$volume$" --format '{{.Name}}'
            if ($LASTEXITCODE -ne 0) { throw 'Unable to list Docker volumes.' }
            if ($existing -or $savedVolume) {
                throw "Local SQL data already exists without its credentials. Restore $credentialsPath or set SHOP_DB_URL to use an existing database."
            }
            $credentials = @{ Admin = New-ShopCredential 'sa'; App = New-ShopCredential 'internet_shop_app' }
            $temporary = "$credentialsPath.new"
            $credentials | Export-Clixml -LiteralPath $temporary
            Move-Item -LiteralPath $temporary -Destination $credentialsPath
        }

        if ($existing) {
            & docker.exe start $container | Out-Null
            if ($LASTEXITCODE -ne 0) { throw "Unable to start $container." }
        } else {
            Write-Host 'Creating the SQL Server container. The first download may take a few minutes.'
            $env:MSSQL_SA_PASSWORD = $credentials.Admin.GetNetworkCredential().Password
            try {
                & docker.exe run --detach --name $container --restart unless-stopped --publish "127.0.0.1:${sqlPort}:1433" --volume "${volume}:/var/opt/mssql" --env ACCEPT_EULA=Y --env MSSQL_PID=Developer --env MSSQL_SA_PASSWORD mcr.microsoft.com/mssql/server:2022-latest | Out-Null
                if ($LASTEXITCODE -ne 0) { throw "Unable to create $container." }
            } finally {
                Remove-Item Env:MSSQL_SA_PASSWORD
            }
        }

        Write-Host 'Waiting for SQL Server...'
        $env:SQLCMDPASSWORD = $credentials.Admin.GetNetworkCredential().Password
        try {
            Wait-ShopSql $container
            @"
IF DB_ID(N'internet-shop') IS NULL CREATE DATABASE [internet-shop];
GO
IF SUSER_ID('internet_shop_app') IS NULL
    CREATE LOGIN [internet_shop_app] WITH PASSWORD = '$($credentials.App.GetNetworkCredential().Password)';
GO
USE [internet-shop];
GO
IF USER_ID('internet_shop_app') IS NULL
    CREATE USER [internet_shop_app] FOR LOGIN [internet_shop_app] WITH DEFAULT_SCHEMA = dbo;
IF IS_ROLEMEMBER('db_owner', 'internet_shop_app') = 0
    ALTER ROLE [db_owner] ADD MEMBER [internet_shop_app];
GO
"@ | & docker.exe exec -i --env SQLCMDPASSWORD $container /opt/mssql-tools18/bin/sqlcmd -S localhost -U sa -C -b | Out-Null
            if ($LASTEXITCODE -ne 0) { throw 'Unable to prepare the shop database.' }
        } finally {
            Remove-Item Env:SQLCMDPASSWORD
        }

        $env:SHOP_DB_URL = "jdbc:sqlserver://127.0.0.1:$sqlPort;databaseName=internet-shop;encrypt=true;trustServerCertificate=true"
        $env:SHOP_DB_USER = $credentials.App.UserName
        $env:SHOP_DB_PASSWORD = $credentials.App.GetNetworkCredential().Password
    } finally {
        $lock.Dispose()
    }
}

try {
    $pom = Join-Path $PSScriptRoot 'demo\pom.xml'
    if (-not (Test-Path -LiteralPath $pom)) { throw 'Keep both launcher files in the project root.' }
    if (-not (Get-Command java.exe -ErrorAction SilentlyContinue)) { throw 'Install JDK 21 or newer and configure PATH.' }
    if (-not (Get-Command mvn.cmd -ErrorAction SilentlyContinue)) { throw 'Install Maven and configure PATH.' }

    if (-not $env:SHOP_DB_URL) { Set-LocalShopDatabase }
    $httpPort = $env:SHOP_HTTP_PORT
    if (-not $httpPort) { $httpPort = '8080' }

    Write-Host "Shop URL: http://127.0.0.1:$httpPort/ (available after Spring Boot starts)"
    & mvn.cmd -f $pom spring-boot:run
    exit $LASTEXITCODE
} catch {
    [Console]::Error.WriteLine($_.Exception.Message)
    exit 1
}
