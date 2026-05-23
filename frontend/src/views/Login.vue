<template>
  <div style="min-height:100vh;display:flex;align-items:center;justify-content:center;background:linear-gradient(135deg,#f5f7fa 0%,#e8ecf1 100%)">
    <el-card style="width:400px;border-radius:12px" shadow="xl">
      <div style="text-align:center;padding:20px 20px 0">
        <div style="font-size:36px;margin-bottom:4px">🦞</div>
        <h2 style="margin:0;color:#303133;font-size:18px">Hadoop 集群管理系统</h2>
        <p style="margin:4px 0 0;color:#909399;font-size:12px">请输入账号密码登录</p>
      </div>

      <div style="padding:16px 20px 20px">
        <el-form ref="formRef" :model="form" :rules="rules" @keyup.enter="handleLogin">
          <el-form-item prop="username">
            <el-input v-model="form.username" placeholder="用户名" size="large" :prefix-icon="User" />
          </el-form-item>
          <el-form-item prop="password">
            <el-input v-model="form.password" type="password" placeholder="密码" size="large" :prefix-icon="Lock" show-password />
          </el-form-item>
        </el-form>

        <!-- 滑块验证码 -->
        <div v-if="!captchaPassed" style="margin-bottom:12px;border:1px solid #e8e8e8;border-radius:8px;overflow:hidden">
          <!-- 图片区域：固定 320×180 与后端一致，居中显示 -->
          <div style="position:relative;width:320px;height:180px;margin:10px auto 0;background:#eee;border-radius:6px;overflow:hidden">
            <img :src="captchaBg" style="width:320px;height:180px;display:block" />
            <!-- 滑块拼图块（拖动时跟随） -->
            <img v-if="captchaSlice && isDragging" :src="captchaSlice"
              :style="{position:'absolute',top:captchaGapY+'px',left:captchaDragX+'px',width:captchaSize+'px',height:captchaSize+'px',zIndex:10}" />
            <!-- 缺口虚线框 -->
            <div :style="{position:'absolute',top:captchaGapY+'px',left:captchaGapX+'px',width:captchaSize+'px',height:captchaSize+'px',border:'2px dashed rgba(255,255,255,0.7)',borderRadius:'6px',pointerEvents:'none'}"></div>
          </div>
          <!-- 滑块轨道：固定 320px，居中 -->
          <div style="padding:8px 0;display:flex;flex-direction:column;align-items:center">
            <div ref="trackRef" style="width:320px;height:36px;background:#e8e8e8;border-radius:18px;position:relative"
              @mousedown.prevent="startDrag" @touchstart.prevent="startDragTouch">
              <div :style="{position:'absolute',left:0,top:0,height:'100%',width:sliderLeft+'px',background:isVerified?'#67c23a':'#409eff',borderRadius:'18px',transition:isDragging?'none':'width 0.3s'}"></div>
              <div :style="{position:'absolute',top:'-2px',left:sliderLeft-18+'px',width:'36px',height:'36px',background:'#fff',borderRadius:'50%',boxShadow:'0 2px 6px rgba(0,0,0,0.25)',display:'flex',alignItems:'center',justifyContent:'center',fontSize:'16px',cursor:'grab',transition:isDragging?'none':'left 0.3s',color:isVerified?'#67c23a':'#666'}">
                {{ isVerified ? '✓' : '→' }}
              </div>
            </div>
            <div style="display:flex;justify-content:space-between;align-items:center;width:320px;margin-top:4px">
              <span style="font-size:12px;color:#909399">{{ isVerified ? '✅ 验证通过' : '拖动滑块完成验证' }}</span>
              <el-button size="small" circle @click="loadCaptcha" title="换一张">↻</el-button>
            </div>
          </div>
        </div>

        <div v-if="error" style="color:#f56c6c;font-size:12px;text-align:center;margin-bottom:8px">{{ error }}</div>

        <el-button type="primary" size="large" style="width:100%" :loading="loading" :disabled="!isVerified" @click="handleLogin">
          {{ loading ? '登录中...' : '登 录' }}
        </el-button>

        <div style="text-align:center;color:#c0c4cc;font-size:12px;margin-top:12px;padding-top:12px;border-top:1px solid #ebeef5">
          默认账号: <span style="color:#909399">admin / admin123</span>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import api from '../api'

const router = useRouter()
const route = useRoute()
const formRef = ref(null)
const loading = ref(false)
const error = ref('')
const trackRef = ref(null)

const form = reactive({ username: localStorage.getItem('saved_user') || '', password: '' })
const rules = { username:[{required:true,message:'请输入用户名',trigger:'blur'}], password:[{required:true,message:'请输入密码',trigger:'blur'}] }

// 验证码（图片/轨道均为 320px，与后端坐标 1:1）
const captchaBg = ref('')
const captchaSlice = ref('')
const captchaId = ref('')
const captchaGapX = ref(0)
const captchaGapY = ref(50)
const captchaSize = ref(40)
const captchaDragX = ref(0)
const isDragging = ref(false)
const isVerified = ref(false)
const sliderLeft = ref(0)

onMounted(() => loadCaptcha())

async function loadCaptcha() {
  isVerified.value = false; isDragging.value = false
  captchaDragX.value = 0; sliderLeft.value = 0
  try {
    const r = await api.get('/api/captcha/generate')
    const d = r.data
    captchaBg.value = d.backgroundImage
    captchaSlice.value = d.sliceImage
    captchaId.value = d.captchaId
    captchaGapX.value = d.gapX
    captchaGapY.value = d.gapY || 50
    captchaSize.value = d.sliceSize
  } catch(e) { console.error(e) }
}

function startDrag(e) {
  if (isVerified.value) return
  isDragging.value = true
  const track = trackRef.value
  const trackRect = track.getBoundingClientRect()
  const trackWidth = track.offsetWidth - 36

  const onMove = (ev) => {
    const clientX = ev.touches ? ev.touches[0].clientX : ev.clientX
    const x = Math.max(0, Math.min(clientX - trackRect.left - 18, trackWidth))
    sliderLeft.value = x + 18
    captchaDragX.value = x
  }
  const onUp = () => {
    isDragging.value = false
    verifyCaptcha()
    document.removeEventListener('mousemove', onMove)
    document.removeEventListener('mouseup', onUp)
    document.removeEventListener('touchmove', onMove)
    document.removeEventListener('touchend', onUp)
  }
  document.addEventListener('mousemove', onMove)
  document.addEventListener('mouseup', onUp)
  document.addEventListener('touchmove', onMove)
  document.addEventListener('touchend', onUp)
}

function startDragTouch(e) {
  startDrag({ clientX: e.touches[0].clientX })
}

async function verifyCaptcha() {
  try {
    // captchaDragX 直接映射到底片 320px 坐标，无需换算
    const r = await api.post('/api/captcha/verify', {
      captchaId: captchaId.value,
      gapX: captchaDragX.value
    })
    if (r.data.success) {
      isVerified.value = true
      // 拼图块和滑块手柄都跳转到缺口位置
      captchaDragX.value = captchaGapX.value
      sliderLeft.value = captchaGapX.value + 18
    } else {
      ElMessage.warning('验证未通过，请重试')
      setTimeout(loadCaptcha, 500)
    }
  } catch(e) {
    loadCaptcha()
  }
}

async function handleLogin() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true; error.value = ''
  try {
    const res = await api.post('/api/auth/login', { username: form.username, password: form.password })
    localStorage.setItem('token', res.data.token)
    localStorage.setItem('saved_user', form.username)
    ElMessage.success('欢迎回来！')
    router.push(route.query.redirect || '/monitor')
  } catch (e) { error.value = e.message || '用户名或密码错误' }
  finally { loading.value = false }
}
</script>