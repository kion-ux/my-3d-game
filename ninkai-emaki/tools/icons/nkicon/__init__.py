"""忍界絵巻 術アイコンの絵具箱。使い方は docs/api/icons.md。

    from nkicon import *
"""
from .core import *      # noqa: F401,F403
from .core import _clean  # noqa: F401
from . import palette as P  # noqa: F401
from .bg import ink  # noqa: F401
from .energy import *    # noqa: F401,F403
from .body import *      # noqa: F401,F403
from .beasts import *    # noqa: F401,F403
from .props import *     # noqa: F401,F403
from .registry import icon  # noqa: F401
import math  # noqa: F401
import numpy as np  # noqa: F401
