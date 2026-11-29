"""multiprocessing.managers, for a plugin, which cannot start processes.

A manager runs in a process of its own, so starting one or connecting to one
raises PermissionError. Making one, and registering types with it, works:
packages do both while they load.
"""

__all__ = ["BaseManager", "SyncManager", "BaseProxy", "Token", "SharedMemoryManager"]

_CANNOT = "plugins cannot start processes, and a manager runs in one"


class Token:
    """Which object of a manager a proxy stands for."""

    def __init__(self, typeid, address, id):
        self.typeid, self.address, self.id = typeid, address, id

    def __repr__(self):
        return "%s(typeid=%r, address=%r, id=%r)" % (type(self).__name__, self.typeid, self.address, self.id)


class BaseProxy:
    def __init__(self, token, serializer, manager=None, authkey=None, exposed=None, incref=True, manager_owned=False):
        raise PermissionError(_CANNOT)


class BaseManager:
    _registry = {}

    def __init__(self, address=None, authkey=None, serializer="pickle", ctx=None, *, shutdown_timeout=1.0):
        self._address = address
        self._serializer = serializer

    @classmethod
    def register(cls, typeid, callable=None, proxytype=None, exposed=None, method_to_typeid=None, create_method=True):
        """Keeps the type; a manager's own method for making one raises."""
        # Each manager class has its own types, beside those of the one it extends.
        if "_registry" not in cls.__dict__:
            cls._registry = cls._registry.copy()
        cls._registry[typeid] = (callable, exposed, method_to_typeid, proxytype)
        if create_method:

            def make(self, /, *args, **kwds):
                raise PermissionError(_CANNOT)

            make.__name__ = typeid
            setattr(cls, typeid, make)

    @property
    def address(self):
        return self._address

    def get_server(self):
        raise PermissionError(_CANNOT)

    def connect(self):
        raise PermissionError(_CANNOT)

    def start(self, initializer=None, initargs=()):
        raise PermissionError(_CANNOT)

    def join(self, timeout=None):
        pass

    def shutdown(self):
        pass

    def __enter__(self):
        self.start()
        return self

    def __exit__(self, exc_type, exc_val, exc_tb):
        self.shutdown()


class SyncManager(BaseManager):
    pass


for _name in (
    "Queue", "JoinableQueue", "Event", "Lock", "RLock", "Semaphore", "BoundedSemaphore", "Condition", "Barrier", "Pool",
    "list", "dict", "Value", "Array", "Namespace",
):
    SyncManager.register(_name)


class SharedMemoryManager(BaseManager):
    def SharedMemory(self, size):
        raise PermissionError(_CANNOT)

    def ShareableList(self, sequence):
        raise PermissionError(_CANNOT)
