import pathlib
import subprocess
import sys
import tempfile

binary = str(pathlib.Path(sys.argv[1]).resolve())
header = 'speed,right_alignment,displacement,openness,label\n'
with tempfile.TemporaryDirectory() as directory:
    p = pathlib.Path(directory)
    for name, n, start in [('train', 20, 0), ('test', 10, 21)]:
        rows = []
        for i in range(start, start+n):
            for label in [0, 1]:
                rows.append(f'{.65+i*.004:.4f},{(.09 if label==0 else .88)+i*.001:.4f},{.45+i*.003:.4f},{.78+i*.002:.4f},{label}\n')
        (p/f'{name}.csv').write_text(header+''.join(rows), encoding='utf-8')
    model = p/'model.txt'
    args = [binary, 'train', str(p/'train.csv'), str(p/'test.csv'), str(model)]
    result = subprocess.run(args, capture_output=True, text=True, check=True)
    print(result.stdout)
    assert 'TP=10 TN=10 FP=0 FN=0' in result.stdout
    for direction, expected in [(0.95, True), (0.08, False)]:
        score = float(subprocess.check_output([binary,'predict',str(model),'.8',str(direction),'.6','.8']))
        assert (score >= .5) == expected
    def reject(cmd, reason):
        result = subprocess.run(cmd, capture_output=True, text=True)
        assert result.returncode != 0 and reason in result.stderr, result
    reject([binary,'train',str(p/'train.csv'),str(p/'train.csv'),str(p/'overlap.txt')], 'overlap')
    reject(args, 'Choose a new model path')
    reject([binary,'predict',str(model),'1.5','.9','.6','.8'], 'outside')
    (p/'bad.txt').write_text('WRONG 0 0 0 0 0', encoding='utf-8')
    reject([binary,'predict',str(p/'bad.txt'),'.8','.9','.6','.8'], 'version')
    (p/'bad.csv').write_text(header+'0.5,0.5,0.5,0.5,2\n', encoding='utf-8')
    reject([binary,'train',str(p/'bad.csv'),str(p/'test.csv'),str(p/'invalid.txt')], 'label')
    assert not (p/'invalid.txt').exists()
    print('Trainer integration checks passed')
