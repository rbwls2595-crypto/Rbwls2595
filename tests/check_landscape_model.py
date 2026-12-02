"""Verify packaged pretrained ONNX model accepts the Android inference contract."""
import numpy as np
import onnxruntime as ort
s=ort.InferenceSession("app/src/main/assets/landscape.onnx",providers=["CPUExecutionProvider"])
feeds={}
for i in s.get_inputs():
    if i.name=="pixel_values":
        feeds[i.name]=np.zeros((1,3,320,320),dtype=np.float32)
    elif i.name=="pixel_mask":
        dtype={"tensor(int64)":np.int64,"tensor(int32)":np.int32,"tensor(bool)":np.bool_}[i.type]
        feeds[i.name]=np.ones((1,320,320),dtype=dtype)
    else:
        raise AssertionError(i.name)
outs=s.run(None,feeds)
cls=next(o for o in outs if o.ndim==3 and o.shape[-1]==172)
mask=next(o for o in outs if o.ndim==4 and o.shape[1]==cls.shape[1])
assert np.isfinite(cls).all() and np.isfinite(mask).all()
print("MaskFormer input/output smoke test passed",cls.shape,mask.shape)
