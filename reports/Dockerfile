FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PIP_NO_CACHE_DIR=1
WORKDIR /srv
COPY pyproject.toml .
RUN pip install --upgrade pip && pip install .
COPY . .
RUN python manage.py collectstatic --noinput -v 0 && useradd -u 10001 rep && chown -R rep /srv
USER rep
EXPOSE 8001
CMD ["sh", "-c", "python manage.py migrate --noinput && gunicorn reports_site.wsgi -b 0.0.0.0:8001 -w 3"]
