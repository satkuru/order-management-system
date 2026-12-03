import jenkins.model.Jenkins
import hudson.security.*
import hudson.plugins.git.*
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.jenkinsci.plugins.workflow.cps.CpsScmFlowDefinition

def j = Jenkins.get()
// Local-only admin user (port is bound to 127.0.0.1)
def realm = new HudsonPrivateSecurityRealm(false)
if (realm.getUser('admin') == null) realm.createAccount('admin', 'admin')
j.setSecurityRealm(realm)
def strategy = new FullControlOnceLoggedInAuthorizationStrategy()
strategy.setAllowAnonymousRead(false)
j.setAuthorizationStrategy(strategy)
j.setNumExecutors(4)

def repo = System.getenv('OMS_REPO_URL') ?: 'https://github.com/satkuru/order-management-system.git'
def branch = System.getenv('OMS_BRANCH') ?: '*/master'
def scm = new GitSCM(GitSCM.createRepoList(repo, null), [new BranchSpec(branch)], null, null, [])
def job = j.getItem('order-management-system') ?: j.createProject(WorkflowJob, 'order-management-system')
job.setDefinition(new CpsScmFlowDefinition(scm, 'Jenkinsfile'))
job.save()
j.save()
