INSERT INTO users (username, email, password, role)
SELECT 'test_user', 'test_user@example.com', 'test-hash', 'USER'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE username = 'test_user');
