"""Snapshot consistente e restauração em um volume novo de chat."""
from contextlib import closing
from pathlib import Path
import os
import shutil
import sqlite3
import sys
import tempfile


def conferir(con):
    if con.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
        raise ValueError("Banco SQLite inválido")
    for tabela in ("memoria", "agendamentos", "notificacoes"):
        con.execute(f"SELECT count(*) FROM {tabela}").fetchone()


def main(acao):
    destino = Path(os.getenv("PETPASS_DB", "/data/petpass.db")).resolve()
    if acao == "restaurar" and destino.exists():
        raise SystemExit("O destino já existe. Use um volume novo.")
    if acao in ("salvar", "conferir") and not destino.is_file():
        raise SystemExit("Banco do chat não encontrado.")
    if acao == "conferir":
        with closing(sqlite3.connect(destino)) as db:
            conferir(db)
        print("SQLite íntegro")
        return
    with tempfile.TemporaryDirectory(dir=destino.parent) as pasta:
        copia = Path(pasta) / "snapshot"
        if acao == "salvar":
            with closing(sqlite3.connect(destino)) as origem, closing(sqlite3.connect(copia)) as saida:
                origem.backup(saida)
                conferir(saida)
            with copia.open("rb") as f:
                shutil.copyfileobj(f, sys.stdout.buffer)
        elif acao == "restaurar":
            with copia.open("xb") as f:
                shutil.copyfileobj(sys.stdin.buffer, f)
            with closing(sqlite3.connect(copia)) as db:
                conferir(db)
            os.chmod(copia, 0o600)
            os.link(copia, destino)
        else:
            raise SystemExit("Use salvar, restaurar ou conferir.")


if __name__ == "__main__":
    main(sys.argv[1])
