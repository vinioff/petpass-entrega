FROM nginxinc/nginx-unprivileged:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY index.html /usr/share/nginx/html/index.html
COPY --chown=101:101 portal/ /usr/share/nginx/html/portal/
USER root
RUN chmod 0644 /etc/nginx/conf.d/default.conf /usr/share/nginx/html/index.html
USER 101
RUN printf 'window.PETPASS_API_URL = window.location.origin;\n' > /tmp/petpass-runtime.js
