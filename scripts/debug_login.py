import requests

def test_user(username, password):
    print(f"\n--- Testing {username} ---")
    r = requests.post('http://localhost:8081/api/auth/login', json={'username': username, 'password': password})
    print("Login status:", r.status_code)
    if r.status_code == 200:
        data = r.json()
        print("Login body:", data)
        token = data['accessToken']
        me_res = requests.get('http://localhost:8081/api/auth/me', headers={'Authorization': f'Bearer {token}'})
        print("GET /api/auth/me:", me_res.status_code, me_res.json())

        inv_res = requests.get('http://localhost:8081/api/inventory?page=0&size=10', headers={'Authorization': f'Bearer {token}'})
        print("GET /api/inventory:", inv_res.status_code, inv_res.text[:150])

        sum_res = requests.get('http://localhost:8081/api/inventory/summary', headers={'Authorization': f'Bearer {token}'})
        print("GET /api/inventory/summary:", sum_res.status_code, sum_res.text[:150])
    else:
        print("Login error:", r.text)

test_user('admin', 'admin123')
test_user('test', 'test1234')
test_user('user1', 'user1234')
