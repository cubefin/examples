require 'json'

module Example
  def self.handle(method, path)
    return [404, { message: 'not found' }] unless method == 'GET' && %w[/ /hello /fail].include?(path)

    status = path == '/fail' ? 500 : 200
    [status, { language: 'Ruby', route: path, status: status,
               message: status == 200 ? 'Ruby example is running' : 'intentional error' }]
  end
end

if $PROGRAM_NAME == __FILE__
  require 'webrick'

  server = WEBrick::HTTPServer.new(BindAddress: ENV.fetch('APP_HOST', '127.0.0.1'),
                                   Port: Integer(ENV.fetch('APP_PORT', '8084')))
  server.mount_proc('/') do |request, response|
    response.status, body = Example.handle(request.request_method, request.path)
    response['Content-Type'] = 'application/json'
    response.body = JSON.generate(body)
  end
  %w[INT TERM].each { |signal| trap(signal) { server.shutdown } }
  server.start
end
