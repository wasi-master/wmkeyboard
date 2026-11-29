"""unittest.case: the test cases unittest itself holds, under CPython's name for them."""

from unittest import (
    FunctionTestCase, SkipTest, TestCase, _id, addModuleCleanup, doModuleCleanups, enterModuleContext,
    expectedFailure, skip, skipIf, skipUnless,
)

__unittest = True
