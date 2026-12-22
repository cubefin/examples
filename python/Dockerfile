FROM python:3.13-slim
WORKDIR /app
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY app.py test_app.py index.html ./
RUN python -m unittest -v && rm test_app.py
ENV APP_HOST=0.0.0.0 PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1
USER 1000:1000
EXPOSE 8081
ENTRYPOINT ["python", "app.py"]
