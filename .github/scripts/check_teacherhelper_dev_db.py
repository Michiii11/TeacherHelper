"""Read-only deployment gate: verify DEV and PROD DB identities differ.

Run only from the authorized DEV CI identity. Never print environment values,
database URLs, passwords, customer records, or subprocess error details.
"""
import json
import pathlib
import subprocess
import sys
import urllib.parse
import zlib

import psycopg

PROJECT = "coral-chiller-474405-d9"
REGION = "europe-west1"


def fail(message):
    print("DEV preflight blocked: " + message)
    sys.exit(1)


def environment(service):
    result = subprocess.run(
        [
            "gcloud", "run", "services", "describe", service,
            "--project", PROJECT, "--region", REGION,
            "--format=json(spec.template.spec.containers[0].env)",
        ],
        capture_output=True, text=True, timeout=30
    )
    if result.returncode:
        fail(f"Cannot read {service} configuration with this identity.")
    try:
        # Keep only values needed for the preflight; never log the response.
        variables = json.loads(result.stdout)["spec"]["template"]["spec"]["containers"][0]["env"]
        wanted = {"DB_URL", "DB_USER", "DB_PASSWORD"} if service.endswith("-development") else {"DB_URL"}
        return {entry["name"]: entry.get("value") for entry in variables if entry["name"] in wanted}
    except (ValueError, KeyError, TypeError, IndexError):
        fail("Database configuration not available in expected form.")


def target(url):
    if not url or not url.startswith("jdbc:postgresql://"):
        fail("DB_URL is not directly verifiable (it may be a secret reference).")
    result = urllib.parse.urlsplit(url[5:])
    if not result.hostname or not result.path.strip("/"):
        fail("DB endpoint or database name missing.")
    # Neon has pooled and direct host names for the same database endpoint.
    normalized = result.hostname.lower().replace("-pooler.", ".")
    return (normalized, result.port or 5432, urllib.parse.unquote(result.path.strip("/"))), result


def checksum(file):
    # Flyway SQL checksum is CRC32 of normalized UTF-8 lines without line endings.
    crc = 0
    for line in file.read_text(encoding="utf-8-sig").splitlines():
        crc = zlib.crc32(line.encode("utf-8"), crc)
    return crc if crc < 2**31 else crc - 2**32


def main():
    dev = environment("teacher-helper-backend-development")
    prod = environment("teacher-helper-backend-production")
    dev_target, url = target(dev.get("DB_URL"))
    prod_target, _ = target(prod.get("DB_URL"))
    if dev_target == prod_target:
        fail("DEV and PROD appear to target the same database. No deployment permitted.")
    print("DEV and PROD configured database identities differ.")

    if not dev.get("DB_USER") or not dev.get("DB_PASSWORD"):
        fail("DEV database credentials are not directly available; no secret lookup attempted.")
    params = urllib.parse.parse_qs(url.query)
    sslmode = params.get("sslmode", ["require" if params.get("ssl") == ["true"] else "prefer"])[0]
    try:
        with psycopg.connect(
            host=url.hostname, port=url.port or 5432,
            dbname=dev_target[2], user=dev["DB_USER"], password=dev["DB_PASSWORD"],
            sslmode=sslmode, connect_timeout=10, autocommit=True,
        ) as connection:
            # Pooler-compatible start: explicitly open a read-only transaction,
            # without a custom startup parameter that some poolers reject.
            connection.execute("BEGIN READ ONLY")
            connection.execute("SET LOCAL statement_timeout = '5s'")
            rows = connection.execute(
                "SELECT version, checksum, success FROM public.flyway_schema_history "
                "WHERE version IS NOT NULL ORDER BY installed_rank"
            ).fetchall()
            orders = connection.execute(
                "SELECT to_regclass('public.testexample') IS NOT NULL OR "
                "to_regclass('public.test_example') IS NOT NULL"
            ).fetchone()[0]
            billing = connection.execute(
                "SELECT to_regclass('public.app_user') IS NOT NULL AND "
                "to_regclass('public.payment_record') IS NOT NULL"
            ).fetchone()[0]
            connection.execute("ROLLBACK")
    except Exception as error:
        # Only report classified, non-sensitive diagnostic information.
        # Never pass the actual server error, URL, credentials or host to logs.
        message = str(error).lower()
        reason = "unclassified"
        for fragment, classification in (
            ("timeout", "timeout"),
            ("could not translate host name", "name resolution"),
            ("connection refused", "connection refused"),
            ("network is unreachable", "network unreachable"),
            ("password authentication failed", "authentication failed"),
            ("certificate verify failed", "TLS verification"),
            ("does not exist", "missing table or database"),
            ("permission denied", "permissions"),
            ("unsupported startup parameter", "pooler parameter"),
        ):
            if fragment in message:
                reason = classification
                break
        state = getattr(error, "sqlstate", None) or "not supplied"
        if not (isinstance(state, str) and len(state) == 5 and state.isalnum()):
            state = "not supplied"
        fail(f"Read-only DEV Flyway history query failed ({reason}; SQLSTATE {state}).")
    if not orders or not billing:
        fail("Expected DEV tables are missing.")
    migrations = pathlib.Path("backend/src/main/resources/db/migration")
    expected = {
        file.name.split("__", 1)[0][1:].replace("_", "."): checksum(file)
        for file in migrations.glob("V*__*.sql")
    }
    applied = set()
    for version, actual_checksum, success in rows:
        if not success:
            fail("DEV history includes a failed migration.")
        if version == "1" and actual_checksum is None:
            continue
        if version not in expected or actual_checksum != expected[version]:
            fail("DEV history contains an unexpected migration or checksum.")
        applied.add(version)
    if not {"2", "3", "20261012.1"}.issubset(applied):
        fail("DEV history differs from the rehearsed billing schema.")
    print("DEV Flyway history and checksums match the tested migration files.")
    print("Applied migration versions:", ", ".join(sorted(applied)))
    print("Expected DEV schema present; no database rows modified.")


if __name__ == "__main__":
    try:
        main()
    except Exception:
        fail("Unexpected read-only preflight failure; no deployment permitted.")
