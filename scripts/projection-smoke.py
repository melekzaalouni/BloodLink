#!/usr/bin/env python3
"""Local three-service protocol smoke test. Uses fresh H2 databases and synthetic fixtures only."""
import contextlib
import json
import os
import pathlib
import socket
import subprocess
import tempfile
import time
import urllib.error
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
MODULES = {
    'donor-service': 'tn.bloodlink.donor.DonorServiceApplication',
    'stock-service': 'tn.bloodlink.stock.StockServiceApplication',
    'hospital-service': 'tn.bloodlink.hospital.HospitalServiceApplication',
}
PASSWORD = 'SyntheticAccount2026'


def ports(count):
    with contextlib.ExitStack() as stack:
        sockets = [stack.enter_context(socket.socket()) for _ in range(count)]
        for sock in sockets:
            sock.bind(('127.0.0.1', 0))
        return [sock.getsockname()[1] for sock in sockets]


def request(port, path, data=None, token=None, expected=200):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    req = urllib.request.Request(f'http://127.0.0.1:{port}{path}', headers=headers,
                                 data=json.dumps(data).encode() if data is not None else None)
    try:
        with urllib.request.urlopen(req, timeout=5) as result:
            assert result.status == expected, (path, result.status, expected)
            return json.load(result)
    except urllib.error.HTTPError as exc:
        if exc.code != expected:
            raise AssertionError((path, exc.code, expected, exc.read().decode())) from exc


def wait_for(proc, port, log):
    deadline = time.monotonic() + 70
    while time.monotonic() < deadline:
        if proc.poll() is not None:
            raise RuntimeError(log.read_text()[-12000:])
        try:
            if request(port, '/actuator/health')['status'] == 'UP':
                return
        except (urllib.error.URLError, TimeoutError, AssertionError):
            pass
        time.sleep(0.5)
    raise RuntimeError('Service did not become healthy: ' + log.read_text()[-8000:])


def stop(proc):
    if proc.poll() is None:
        proc.terminate()
        try:
            proc.wait(timeout=15)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait()


def main():
    canonical = (ROOT / 'contracts/bank-projection.proto').read_bytes()
    for module in ('donor-service', 'stock-service'):
        assert (ROOT / module / 'src/main/proto/bank-projection.proto').read_bytes() == canonical
    assert (ROOT / 'contracts/hospital.xsd').read_bytes() == (ROOT / 'hospital-service/src/main/resources/xsd/hospital.xsd').read_bytes()
    dport, sport, grpc, hport = ports(4)
    with tempfile.TemporaryDirectory(prefix='bloodlink-projection-test-') as tmp, contextlib.ExitStack() as stack:
        directory = pathlib.Path(tmp)
        csv = directory / 'places.csv'
        csv.write_text('kind;code;name;city;email;initialPassword\n'
                       f'HOSPITAL;TEST-H;Fixture Hospital;Tunis;hospital@example.test;{PASSWORD}\n'
                       f'BANK;TEST-B;Fixture Bank;Tunis;bank@example.test;{PASSWORD}\n')
        key = 'Fixture_Projection_Internal_Key_Only_2026'
        classpaths, dbs = {}, {}
        applications = []
        for module in MODULES:
            target = directory / (module + '.cp')
            subprocess.run([os.environ.get('MVN', 'mvn'), '-q', '-f', str(ROOT / module / 'pom.xml'), '-DskipTests',
                            'package', 'dependency:build-classpath', '-Dmdep.includeScope=test',
                            '-Dmdep.outputFile=' + str(target)], check=True)
            cp = target.read_text().strip()
            classpaths[module] = cp
            dbs[module] = 'jdbc:h2:file:' + str(directory / module) + ';MODE=PostgreSQL'

        def launch(module, port, *overrides):
            log_path = directory / (module + '.log')
            log = stack.enter_context(log_path.open('w'))
            clean_env = {'PATH': os.environ['PATH'], 'HOME': os.environ.get('HOME', '/tmp')}
            proc = subprocess.Popen(['java', '-Xmx220m', '-cp', str(ROOT / module / 'target/classes') + os.pathsep + classpaths[module], MODULES[module],
                                     '--server.address=127.0.0.1', f'--server.port={port}', '--spring.datasource.url=' + dbs[module],
                                     '--spring.datasource.driver-class-name=org.h2.Driver', '--spring.datasource.username=sa',
                                     '--spring.datasource.password=', '--spring.jpa.hibernate.ddl-auto=update',
                                     '--bloodlink.projection.key=' + key, *overrides],
                                    env=clean_env, stdout=log, stderr=subprocess.STDOUT)
            stack.callback(stop, proc)
            applications.append(proc)
            return proc, log_path

        dp, dlog = launch('donor-service', dport, '--bloodlink.projection.enabled=true', '--bloodlink.projection.delay-ms=140', '--bloodlink.projection.retry-max-seconds=2',
                          '--bloodlink.projection.private-network-plaintext=true', f'--bloodlink.projection.stock-target=127.0.0.1:{grpc}',
                          f'--bloodlink.projection.hospital-url=http://127.0.0.1:{hport}/ws', '--bloodlink.access.places-file=' + str(csv))
        wait_for(dp, dport, dlog)
        prefix = '/api/v1'
        def login(role, email):
            return request(dport, prefix + '/access/login', {'role': role, 'email': email, 'password': PASSWORD})['token']
        hospital = login('HOSPITAL', 'hospital@example.test')
        bank = login('BANK', 'bank@example.test')
        url = prefix + '/bank-requests'
        created = request(dport, url, {'bankCode': 'TEST-B', 'bloodType': 'O+', 'units': 3}, hospital, 201)
        assert created['status'] == 'SENT'
        item = url + '/' + str(created['id'])
        assert request(dport, item + '/accept', {}, bank)['status'] == 'ACCEPTED'
        request(dport, item + '/accept', {}, bank, 409)
        assert request(dport, item + '/deliver', {}, bank)['status'] == 'DELIVERED'
        assert next(r for r in request(dport, prefix + '/bank-stock', token=bank) if r['bloodType'] == 'O+')['units'] == 37
        # Services were unreachable during all four writes. The source API must not go down with them.
        sp, slog = launch('stock-service', sport, f'--grpc.server.port={grpc}', '--grpc.server.address=127.0.0.1')
        hp, hlog = launch('hospital-service', hport)
        wait_for(sp, sport, slog)
        wait_for(hp, hport, hlog)
        time.sleep(15)
        for p in reversed(applications):
            stop(p)

        def sql(module, statement):
            h2 = next(s for s in classpaths[module].split(os.pathsep) if '/h2/' in s)
            result = subprocess.run(['java', '-cp', h2, 'org.h2.tools.Shell', '-url', dbs[module], '-user', 'sa',
                                     '-password', '', '-sql', statement], check=True, text=True, capture_output=True)
            return result.stdout.splitlines()
        checks = [
            ('donor-service', 'SELECT COUNT(*) FROM projection_outbox', '0'),
            ('stock-service', "SELECT units FROM bank_stock_projection WHERE bank_code = 'TEST-B' AND blood_type = 'O+'", '37'),
            ('hospital-service', 'SELECT state FROM hospital_workflow_projection', 'DELIVERED'),
        ]
        for module, query, expected in checks:
            result = sql(module, query)
            if not (len(result) >= 3 and result[1].strip() == expected and '(1 row,' in result[2]):
                for log in sorted(directory.glob('*.log')):
                    print(log.name, log.read_text()[-10000:])
                raise AssertionError((module, query, result))
        print('Synthetic smoke passed: REST remained available during outage; gRPC stock and SOAP workflow converged; outbox drained.')


if __name__ == '__main__':
    main()
