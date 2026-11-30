FROM ruby:3.4-slim
WORKDIR /app
COPY Gemfile ./
RUN bundle install
COPY app.rb app_test.rb ./
RUN bundle exec ruby app_test.rb
ENV APP_HOST=0.0.0.0
USER 1000:1000
EXPOSE 8084
ENTRYPOINT ["bundle", "exec", "ruby", "app.rb"]
