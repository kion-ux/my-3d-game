"""装備の立体を書き出す入口。使い方は soubi_kit.py の頭に。"""
import os
import sys

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..')))
    from nk.content import soubi_kit
    soubi_kit.main(sys.argv[1:])
