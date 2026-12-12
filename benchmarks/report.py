"""Print the median of the 12 iteration means for each engine and scenario."""
import json
import statistics
import sys
from pathlib import Path


scores = {}
for row in json.loads(Path(sys.argv[1]).read_text()):
    metric = row['primaryMetric']
    raw = metric['rawData']
    if row['mode'] != 'avgt' or metric['scoreUnit'] != 'ns/op' or list(map(len, raw)) != [6, 6]:
        raise ValueError('Expected two forks of six average-time iterations in ns/op')
    key = row['params']['engine'], row['benchmark'].split('.')[-1]
    if key in scores:
        raise ValueError(f'Duplicate result for {key}')
    scores[key] = statistics.median(value for fork in raw for value in fork)

print('| Layout | Operation | GUIL | taffy-java | Yoga |')
print('| --- | --- | ---: | ---: | ---: |')
for group in ('Grid', 'Flex'):
    for operation in ('first', 'changed', 'cached', 'build'):
        unit, divisor = ('ns', 1) if operation == 'cached' else ('µs', 1000)
        values = []
        for engine in ('Guil', 'Taffy', 'Yoga'):
            if group == 'Grid' and engine == 'Yoga':
                values.append('—')
            else:
                ns = scores[engine + group, operation]
                values.append(f'{ns / divisor:,.2f}')
        print(f'| {group} | {operation} ({unit}/op) | ' + ' | '.join(values) + ' |')
