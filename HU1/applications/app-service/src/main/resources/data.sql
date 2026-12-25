INSERT INTO persons (name, identification_number, email)
VALUES ('Usuario de Script', '000000', 'usuario@script.com') ON CONFLICT (email) DO NOTHING;