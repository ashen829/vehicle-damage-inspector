import tomllib
from pathlib import Path

DATABASE_LIBRARIES = {
    "aiosqlite",
    "asyncpg",
    "django",
    "mysqlclient",
    "peewee",
    "pg8000",
    "psycopg",
    "psycopg-binary",
    "psycopg2",
    "psycopg2-binary",
    "pymongo",
    "pymysql",
    "redis",
    "sqlalchemy",
    "sqlmodel",
}


def test_worker_has_no_database_library() -> None:
    """The worker must never talk to the database. This catches the common libraries."""
    lock = tomllib.loads((Path(__file__).parents[1] / "uv.lock").read_text())
    names = {package["name"] for package in lock["package"]}

    assert "onnxruntime" in names
    assert names.isdisjoint(DATABASE_LIBRARIES)
