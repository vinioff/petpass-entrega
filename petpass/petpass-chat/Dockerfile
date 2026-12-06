FROM python:3.12-slim

ENV PYTHONUNBUFFERED=1 PIP_NO_CACHE_DIR=1
WORKDIR /app

COPY requirements.txt .
RUN pip install -r requirements.txt

RUN useradd --system --uid 10001 --home-dir /app petpass \
    && mkdir /data && chown petpass /data
COPY --chown=petpass *.py ./

USER petpass
ENV PETPASS_DB=/data/petpass.db
EXPOSE 5000

# 1 processo com várias threads: o histórico das conversas e o agendador de lembretes ficam em memória.
CMD ["gunicorn", "-w", "1", "--threads", "8", "--timeout", "120", "-b", "0.0.0.0:5000", "app:app"]
