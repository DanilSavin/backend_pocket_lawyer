FROM python:3.11-slim AS deps
ENV PYTHONDONTWRITEBYTECODE=1 OPENBLAS_NUM_THREADS=1 OMP_NUM_THREADS=1
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir --disable-pip-version-check -r requirements.txt
FROM deps
COPY redactor.py server.py ./
USER 65534:65534
CMD ["gunicorn","--bind","0.0.0.0:8000","--timeout","240","--worker-tmp-dir","/tmp","server:application"]
