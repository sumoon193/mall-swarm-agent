FROM docker.elastic.co/elasticsearch/elasticsearch:8.18.8

USER root
RUN bin/elasticsearch-plugin install --batch https://get.infini.cloud/elasticsearch/analysis-ik/8.18.8
USER elasticsearch
