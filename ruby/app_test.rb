require 'minitest/autorun'
require_relative 'app'

class ExampleTest < Minitest::Test
  def test_success_routes
    %w[/ /hello].each do |path|
      status, body = Example.handle('GET', path)
      assert_equal 200, status
      assert_equal 'Ruby', body[:language]
      assert_equal path, body[:route]
    end
  end

  def test_error_routes
    assert_equal 500, Example.handle('GET', '/fail').first
    assert_equal 404, Example.handle('GET', '/missing').first
    assert_equal 404, Example.handle('POST', '/').first
  end
end
