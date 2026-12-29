-- What virtualKey.lua and game.lua need from LOVE and the rest of Techmino in order to load and run.
-- `any` stands in for everything visual or audible: indexing it or calling it gives it back.
local any=setmetatable({},{__index=function(t) return t end,__call=function(t) return t end})
function NULL() end

GC,FONT,CHAR,SFX,DiscordRPC,TIME,getFont=any,any,any,any,any,any,any
VIB,checkWarning=NULL,NULL
TEXTOBJ={modeName={getWidth=function() return 100 end}}
WIDGET={newKey=function(w) return w end,newSlider=function(w) return w end}
TABLE={
    combine=function(a,b)
        local t={}
        for _,v in ipairs(a) do t[#t+1]=v end
        for _,v in ipairs(b) do t[#t+1]=v end
        return t
    end,
    extract=function(t,key)
        local r={}
        for i,v in ipairs(t) do r[i]=v[key] end
        return r
    end,
    kvSwap=function(t)
        local r={}
        for k,v in pairs(t) do r[v]=k end
        return r
    end,
}

SETTING={VKSwitch=true,VKSFX=0,VKVIB=0,vib=0,menuPos='right'}
VK_ORG={}
for i=1,20 do VK_ORG[i]={ava=false,x=0,y=0,r=30} end

-- scene.enter() starts a game the way resetGameData does, as far as the virtual keys are concerned
SCN={}
GAME={init=true,replaying=false,tasUsed=false,curMode={name=''}}
function resetGameData() VK.restore() end

-- Fingers on the screen: x1,y1,x2,y2... The transform is the identity, so they are already in 1280x720 units.
TOUCHES={}
love={
    graphics=any,
    touch={
        getTouches=function()
            local ids={}
            for i=1,#TOUCHES/2 do ids[i]=i end
            return ids
        end,
        getPosition=function(id) return TOUCHES[2*id-1],TOUCHES[2*id] end,
    },
}
SCR={xOy={inverseTransformPoint=function(_,x,y) return x,y end}}

-- Logs each press, and each release that has an effect (the game "releases" untouched keys on every move event),
-- together with VK's isDown at that moment, which shows whether the player or the button was updated first.
EVENTS={}
local function log(sign,id) EVENTS[#EVENTS+1]=sign..id..' '..tostring(VK.keys[id].isDown) end
local player={frameRun=0,waiting=0,falling=0,gameEnv={},keyAvailable={},keyPressing={},update=NULL}
for i=1,20 do player.keyAvailable[i]=true end
function player:pressKey(id)
    log('+',id)
    self.keyPressing[id]=true
end
function player:releaseKey(id)
    if self.keyPressing[id] then log('-',id) end
    self.keyPressing[id]=false
end
PLAYERS={player}
