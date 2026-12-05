$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
Push-Location $projectRoot
try {
	$containerName = "love-trial-db"
	$containerEnvironment = & docker inspect --format '{{range .Config.Env}}{{println .}}{{end}}' $containerName
	if ($LASTEXITCODE -ne 0) {
		throw "Docker container '$containerName' was not found. Start Docker Desktop and create the database with 'docker compose up -d db'."
	}

	$passwordEntry = $containerEnvironment |
		Where-Object { $_.StartsWith("POSTGRES_PASSWORD=") } |
		Select-Object -First 1
	if (-not $passwordEntry) {
		throw "The database container does not have POSTGRES_PASSWORD configured. Recreate it with the project's compose.yaml."
	}
	$dbPassword = $passwordEntry.Substring("POSTGRES_PASSWORD=".Length)
	if ([string]::IsNullOrWhiteSpace($dbPassword)) {
		throw "POSTGRES_PASSWORD is empty in the database container."
	}

	& docker start $containerName | Out-Null
	if ($LASTEXITCODE -ne 0) {
		throw "Could not start '$containerName'. Check that Docker Desktop is running."
	}

	$databaseReady = $false
	for ($attempt = 0; $attempt -lt 30; $attempt++) {
		& docker exec $containerName pg_isready -U love_trial_user -d love_trial | Out-Null
		if ($LASTEXITCODE -eq 0) {
			$databaseReady = $true
			break
		}
		Start-Sleep -Seconds 2
	}
	if (-not $databaseReady) {
		throw "PostgreSQL did not become ready in time."
	}

	# The official PostgreSQL image uses local socket access inside the container.
	# Align the persisted database role with the password configured on the container.
	$escapedPassword = $dbPassword.Replace("'", "''")
	$sql = "ALTER ROLE love_trial_user WITH PASSWORD '$escapedPassword';"
	$sql | & docker exec -i $containerName psql -v ON_ERROR_STOP=1 -U love_trial_user -d love_trial
	if ($LASTEXITCODE -ne 0) {
		throw "Could not synchronize the database user's password."
	}

	$env:DB_PASSWORD = $dbPassword
	& .\mvnw.cmd spring-boot:run
	exit $LASTEXITCODE
}
finally {
	Pop-Location
}
